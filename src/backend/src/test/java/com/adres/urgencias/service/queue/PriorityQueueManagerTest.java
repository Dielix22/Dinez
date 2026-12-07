package com.adres.urgencias.service.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.adres.urgencias.shared.domain.DuplicatePatientException;
import com.adres.urgencias.shared.domain.InvalidDataException;
import com.adres.urgencias.shared.domain.Ticket;
import com.adres.urgencias.shared.domain.TriageLevel;
import com.adres.urgencias.testsupport.InMemoryTicketRepository;
import com.adres.urgencias.testsupport.InMemoryWaitLimitRepository;
import com.adres.urgencias.service.wait.WaitTimeManager;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.time.Clock;
import java.time.ZoneId;

class PriorityQueueManagerTest {

    private static final LocalDate DATE = LocalDate.of(2026, 11, 12);
    private static final LocalDateTime BASE_TIME = LocalDateTime.of(2026, 11, 12, 9, 0);
  private static final LocalDateTime NOW =
    BASE_TIME.plusHours(5);

  private static final ZoneId ZONE =
    ZoneId.of("America/Bogota");

  private static final Clock CLOCK =
    Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE);

    private PriorityQueueManager queueManager;

    @BeforeEach
    void setUp() {
      queueManager =
        new PriorityQueueManager(
          new InMemoryTicketRepository(),
          new WaitTimeManager(
            new InMemoryWaitLimitRepository()),
          CLOCK);
    }

    private static Ticket ticket(String number, String patientId, int minute, TriageLevel level) {
        return new Ticket(null, DATE, number, patientId, BASE_TIME.plusMinutes(minute), level, 1, null);
    }

    private Ticket enqueue(
      String number,
      String patientId,
      int waitingMinutes,
      TriageLevel level) {

      int arrivalMinute = 300 - waitingMinutes;

      return queueManager.addPatient(
        ticket(number, patientId, arrivalMinute, level));
    }
    // REQ-04, BR-TRG-02
    @Test
    void shouldAssignSequentialPositionsPerLevelAndOrderByUrgencyAndArrival() {
        // Arrange / Act
        Ticket level4First = queueManager.addPatient(ticket("T4-001", "PAT-4A", 0, TriageLevel.LEVEL_4));
        Ticket level2First = queueManager.addPatient(ticket("T2-001", "PAT-2A", 1, TriageLevel.LEVEL_2));
        Ticket level2Second = queueManager.addPatient(ticket("T2-002", "PAT-2B", 2, TriageLevel.LEVEL_2));

        // Assert
        assertEquals(1, level4First.getPosition());
        assertEquals(1, level2First.getPosition());
        assertEquals(2, level2Second.getPosition());
        assertTrue(queueManager.patientExists("PAT-2B"));
        assertFalse(queueManager.patientExists("PAT-999"));

        List<Ticket> ordered = queueManager.getOrderedList();
        assertEquals(List.of(level2First, level2Second, level4First), ordered);
    }

    // REQ-04 scenario 4
    @Test
    void shouldRejectDuplicatePatientInSameOrDifferentLevel() {
        // Arrange
        queueManager.addPatient(ticket("T3-001", "PAT-100", 0, TriageLevel.LEVEL_3));
        Ticket duplicateDifferentLevel = ticket("T2-001", "PAT-100", 5, TriageLevel.LEVEL_2);

        // Act / Assert
        DuplicatePatientException exception =
                assertThrows(DuplicatePatientException.class, () -> queueManager.addPatient(duplicateDifferentLevel));
        assertEquals("PACIENTE_DUPLICADO", exception.getErrorCode());
    }

    @Test
    void shouldRejectNullTicketAndLevelOneTicket() {
        // Act / Assert
        assertThrows(InvalidDataException.class, () -> queueManager.addPatient(null));
        assertThrows(InvalidDataException.class, () -> ticket("T1-001", "PAT-1", 0, TriageLevel.LEVEL_1));
    }

    @Test
    void shouldReturnEmptyWhenNoPatientsAreWaiting() {
      // Act / Assert
      assertTrue(queueManager.nextPatient().isEmpty());
    }

    @Test
    void shouldRetireTheOnlyWaitingPatient() {
      // Arrange
      Ticket expected = enqueue(
        "T3-001", "PAT-1", 20, TriageLevel.LEVEL_3);

      // Act
      Ticket selected = queueManager.nextPatient().orElseThrow();

      // Assert
      assertEquals(expected.getTicketId(), selected.getTicketId());
      assertFalse(selected.isWaiting());
      assertEquals(NOW, selected.getExitTime().orElseThrow());
      assertTrue(queueManager.getOrderedList().isEmpty());
      assertFalse(queueManager.patientExists("PAT-1"));
    }

    // BR-TRG-02
    @Test
    void shouldSelectMostUrgentLevelWhenNoLimitIsExceeded() {
      // Arrange
      enqueue("T4-001", "PAT-4", 50, TriageLevel.LEVEL_4);
      enqueue("T3-001", "PAT-3", 40, TriageLevel.LEVEL_3);
      enqueue("T2-001", "PAT-2", 20, TriageLevel.LEVEL_2);

      // Act
      Ticket selected = queueManager.nextPatient().orElseThrow();

      // Assert
      assertEquals("PAT-2", selected.getPatientId());
      assertEquals(2, queueManager.getOrderedList().size());
    }

    // REQ-11
    @Test
    void shouldPrioritizePatientWhoExceededWaitLimit() {
      // Arrange
      enqueue("T2-001", "PAT-2", 20, TriageLevel.LEVEL_2);
      enqueue("T3-001", "PAT-3", 100, TriageLevel.LEVEL_3);

      // Act
      Ticket selected = queueManager.nextPatient().orElseThrow();

      // Assert
      assertEquals("PAT-3", selected.getPatientId());
    }

  // REQ-11
    @Test
    void shouldSelectPatientWithGreatestExceededWaitTime() {
      // Arrange
      enqueue("T2-001", "PAT-2", 45, TriageLevel.LEVEL_2);
      enqueue("T3-001", "PAT-3", 100, TriageLevel.LEVEL_3);
      enqueue("T5-001", "PAT-5", 250, TriageLevel.LEVEL_5);

      // Act
      Ticket selected = queueManager.nextPatient().orElseThrow();

      // Assert
      assertEquals("PAT-3", selected.getPatientId());
    }

    // BR-TRG-02
    @Test
    void shouldRespectArrivalOrderWithinSameLevel() {
      // Arrange
      enqueue("T3-001", "PAT-FIRST", 30, TriageLevel.LEVEL_3);
      enqueue("T3-002", "PAT-SECOND", 20, TriageLevel.LEVEL_3);

      // Act
      Ticket first = queueManager.nextPatient().orElseThrow();
      Ticket second = queueManager.nextPatient().orElseThrow();

      // Assert
      assertEquals("PAT-FIRST", first.getPatientId());
      assertEquals("PAT-SECOND", second.getPatientId());
      assertTrue(queueManager.nextPatient().isEmpty());
    }

    @Test
    void shouldNotPrioritizeTicketExactlyAtWaitLimit() {
      // Arrange
      enqueue("T2-001", "PAT-2", 20, TriageLevel.LEVEL_2);
      enqueue("T3-001", "PAT-3", 60, TriageLevel.LEVEL_3);

      // Act
      Ticket selected = queueManager.nextPatient().orElseThrow();

      // Assert
      assertEquals("PAT-2", selected.getPatientId());
    }

    @Test
    void shouldPreferMoreUrgentLevelWhenExcessIsEqual() {
      // Arrange
      enqueue("T2-001", "PAT-2", 50, TriageLevel.LEVEL_2);
      enqueue("T3-001", "PAT-3", 80, TriageLevel.LEVEL_3);

      // Act
      Ticket selected = queueManager.nextPatient().orElseThrow();

      // Assert
      assertEquals("PAT-2", selected.getPatientId());
    }

    @Test
    void shouldSelectAnotherPatientWhenFirstWasAlreadyRetired() {
      // Arrange
      InMemoryTicketRepository repository =
        new InMemoryTicketRepository() {

          private boolean firstAttempt = true;

          @Override
          public boolean markAttended(
            long ticketId,
            LocalDateTime attendedAt) {

            if (firstAttempt) {
              firstAttempt = false;
              super.markAttended(ticketId, attendedAt);
              return false;
            }

            return super.markAttended(ticketId, attendedAt);
          }
        };

      queueManager = new PriorityQueueManager(
        repository,
        new WaitTimeManager(new InMemoryWaitLimitRepository()),
        CLOCK);

      enqueue("T2-001", "PAT-FIRST", 20, TriageLevel.LEVEL_2);
      enqueue("T3-001", "PAT-SECOND", 20, TriageLevel.LEVEL_3);

      // Act
      Ticket selected = queueManager.nextPatient().orElseThrow();

      // Assert
      assertEquals("PAT-SECOND", selected.getPatientId());
      assertTrue(queueManager.getOrderedList().isEmpty());
    }

    @Test
    void shouldFailWhenRetirementRepeatedlyFails() {
      // Arrange
      InMemoryTicketRepository repository =
        new InMemoryTicketRepository() {

          @Override
          public boolean markAttended(
            long ticketId,
            LocalDateTime attendedAt) {
            return false;
          }
        };

      queueManager = new PriorityQueueManager(
        repository,
        new WaitTimeManager(new InMemoryWaitLimitRepository()),
        CLOCK);

      enqueue("T2-001", "PAT-1", 20, TriageLevel.LEVEL_2);

      // Act / Assert
      assertThrows(
        IllegalStateException.class,
        () -> queueManager.nextPatient());

      assertEquals(1, queueManager.getOrderedList().size());
    }
}
