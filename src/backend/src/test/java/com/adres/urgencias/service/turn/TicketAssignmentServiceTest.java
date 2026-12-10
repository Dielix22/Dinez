package com.adres.urgencias.service.turn;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.adres.urgencias.persistence.turn.repository.PatientRepository;
import com.adres.urgencias.service.queue.PriorityQueueManager;
import com.adres.urgencias.service.wait.WaitTimeManager;
import com.adres.urgencias.shared.domain.DuplicatePatientException;
import com.adres.urgencias.shared.domain.InvalidDataException;
import com.adres.urgencias.shared.domain.TriageLevel;
import com.adres.urgencias.testsupport.InMemoryTicketCounterRepository;
import com.adres.urgencias.testsupport.InMemoryTicketRepository;
import com.adres.urgencias.testsupport.InMemoryWaitLimitRepository;
import com.adres.urgencias.turn.application.WaitingTicket;
import com.adres.urgencias.turn.domain.Patient;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * What the API does around the ticket assigner (REQ-04): store the patient, then assign. Uses the
 * real domain objects and a fake patient storage; no Spring, no database.
 */
class TicketAssignmentServiceTest {

    private static final ZoneId HOSPITAL_ZONE = ZoneId.of("America/Bogota");
    /** 10:00 in Bogotá on 12 November 2026. */
    private static final Instant NOW = Instant.parse("2026-11-12T15:00:00Z");

    private InMemoryPatientRepository patients;
    private TicketAssignmentService service;
    private MutableClock clock;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(NOW, HOSPITAL_ZONE);
        PriorityQueueManager priorityQueueManager =
                new PriorityQueueManager(
                        new InMemoryTicketRepository(),
                        new WaitTimeManager(new InMemoryWaitLimitRepository()),
                        clock);
        TicketAssigner ticketAssigner =
                new TicketAssigner(
                        priorityQueueManager, new InMemoryTicketCounterRepository(), clock);
        patients = new InMemoryPatientRepository();
        service =
                new TicketAssignmentService(patients, ticketAssigner, priorityQueueManager, clock);
    }

    private TicketAssignmentResult assign(String patientId, Integer level) {
        return service.assignTicket(patientId, "79456123", "Jorge", "Castaño", level);
    }

    @Test
    void storesThePatientAndAssignsTheTicket() {
        TicketAssignmentResult result = assign("P-1001", 3);

        assertFalse(result.isImmediateCare());
        assertEquals("P-1001", result.patientId());
        assertEquals(3, result.level());
        assertEquals("T3-001", result.ticket().ticketNumber());
        assertEquals(1, result.ticket().position());
        Patient stored = patients.find("P-1001");
        assertEquals("79456123", stored.getDocument());
        assertEquals("Jorge", stored.getFirstName());
        assertEquals("Castaño", stored.getLastName());
        assertEquals(TriageLevel.LEVEL_3, stored.getTriageLevel());
    }

    @Test
    void arrivalTimeIsAnInstantWhateverTheHospitalTimeZone() {
        TicketAssignmentResult result = assign("P-1001", 3);

        assertEquals(NOW, result.ticket().arrivalTime());
    }

    // REQ-04 scenario 2 / BR-TRG-03.
    @Test
    void levelOneStoresThePatientButAssignsNoTicket() {
        TicketAssignmentResult result = assign("P-1001", 1);

        assertTrue(result.isImmediateCare());
        assertNull(result.ticket());
        assertEquals(1, result.level());
        assertEquals(TriageLevel.LEVEL_1, patients.find("P-1001").getTriageLevel());
        assertTrue(service.listWaitingTickets().isEmpty());
    }

    // REQ-04 scenario 4.
    @Test
    void waitingPatientIsRejectedAndItsStoredDataIsNotTouched() {
        assign("P-1001", 3);

        assertThrows(
                DuplicatePatientException.class,
                () -> service.assignTicket("P-1001", "000", "Other", "Name", 5));
        assertThrows(DuplicatePatientException.class, () -> assign("P-1001", 1));

        assertEquals(1, service.listWaitingTickets().size());
        assertEquals("Jorge", patients.find("P-1001").getFirstName());
        assertEquals(TriageLevel.LEVEL_3, patients.find("P-1001").getTriageLevel());
    }

    // REQ-04 scenario 5.
    @Test
    void invalidDataIsRejectedBeforeAnythingIsStored() {
        assertThrows(InvalidDataException.class, () -> assign("P-1001", null));
        assertThrows(InvalidDataException.class, () -> assign("P-1001", 0));
        assertThrows(InvalidDataException.class, () -> assign("P-1001", 6));
        assertThrows(InvalidDataException.class, () -> assign("   ", 3));
        assertThrows(InvalidDataException.class, () -> assign(null, 3));
        assertThrows(
                InvalidDataException.class,
                () -> service.assignTicket("P-1001", " ", "Jorge", "Castaño", 3));
        assertThrows(
                InvalidDataException.class,
                () -> service.assignTicket("P-1001", "79456123", null, "Castaño", 3));
        assertThrows(
                InvalidDataException.class,
                () -> service.assignTicket("P-1001", "79456123", "Jorge", "", 3));

        assertTrue(patients.isEmpty());
        assertTrue(service.listWaitingTickets().isEmpty());
    }

    @Test
    void surroundingSpacesAreRemovedSoTheyDoNotHideADuplicate() {
        assign("P-1001", 3);

        assertThrows(DuplicatePatientException.class, () -> assign("  P-1001 ", 3));
    }

    // BR-TRG-02.
    @Test
    void listsMostUrgentLevelFirstAndArrivalOrderWithinALevel() {
        assign("P-1", 4);
        assign("P-2", 3);
        assign("P-3", 3);
        assign("P-4", 2);

        List<String> numbers =
                service.listWaitingTickets().stream().map(WaitingTicket::ticketNumber).toList();

        assertEquals(List.of("T2-001", "T3-001", "T3-002", "T4-001"), numbers);
    }

    // The number restarts every day: the date tells apart two tickets with the same number.
    @Test
    void listedTicketsCarryTheirTicketDate() {
        assign("P-1", 3);

        assertEquals(
                java.time.LocalDate.of(2026, 11, 12), service.listWaitingTickets().get(0).ticketDate());
    }

    @Test
    void tooLongValuesAreRejectedBeforeAnythingIsStored() {
        assertThrows(InvalidDataException.class, () -> assign("x".repeat(51), 3));

        assertTrue(patients.isEmpty());
    }

    // REQ-11: a ticket that exceeded its wait limit is called before a more urgent level.
    @Test
    void attendNextPatientCallsFirstATicketThatExceededItsWaitLimit() {
        // Arrange: level 4 (limit 120 min) has waited 150 min; level 2 (limit 30 min) only 1 min.
        assign("P-4", 4);
        clock.advance(Duration.ofMinutes(149));
        assign("P-2", 2);
        clock.advance(Duration.ofMinutes(1));

        // Act
        Optional<WaitingTicket> called = service.attendNextPatient();

        // Assert
        assertEquals("T4-001", called.orElseThrow().ticketNumber());
        List<String> waiting =
                service.listWaitingTickets().stream().map(WaitingTicket::ticketNumber).toList();
        assertEquals(List.of("T2-001"), waiting);
    }

    // BR-TRG-02: with no limit exceeded, the most urgent level goes first.
    @Test
    void attendNextPatientCallsTheMostUrgentLevelWhenNoLimitIsExceeded() {
        // Arrange
        assign("P-4", 4);
        assign("P-2", 2);

        // Act
        Optional<WaitingTicket> called = service.attendNextPatient();

        // Assert
        assertEquals("T2-001", called.orElseThrow().ticketNumber());
        assertEquals(1, service.listWaitingTickets().size());
    }

    @Test
    void attendNextPatientIsEmptyWhenNobodyIsWaiting() {
        // Act
        Optional<WaitingTicket> called = service.attendNextPatient();

        // Assert
        assertTrue(called.isEmpty());
    }

    /** Fake storage: no database. */
    private static final class InMemoryPatientRepository implements PatientRepository {

        private final Map<String, Patient> patients = new HashMap<>();

        @Override
        public void save(Patient patient) {
            patients.put(patient.getPatientId(), patient);
        }

        Patient find(String patientId) {
            return patients.get(patientId);
        }

        boolean isEmpty() {
            return patients.isEmpty();
        }
    }

    /** Clock the tests move forward, to make a ticket exceed its wait limit. */
    private static final class MutableClock extends Clock {

        private Instant instant;
        private final ZoneId zone;

        MutableClock(Instant instant, ZoneId zone) {
            this.instant = instant;
            this.zone = zone;
        }

        void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId newZone) {
            return new MutableClock(instant, newZone);
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
