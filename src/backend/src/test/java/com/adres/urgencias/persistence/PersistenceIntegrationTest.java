package com.adres.urgencias.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.adres.urgencias.persistence.queue.repository.TicketRepository;
import com.adres.urgencias.persistence.turn.repository.PatientRepository;
import com.adres.urgencias.persistence.turn.repository.TicketCounterRepository;
import com.adres.urgencias.persistence.wait.repository.WaitLimitRepository;
import com.adres.urgencias.service.turn.TicketAssignmentResult;
import com.adres.urgencias.service.turn.TicketAssignmentService;
import com.adres.urgencias.shared.domain.DuplicatePatientException;
import com.adres.urgencias.shared.domain.InvalidDataException;
import com.adres.urgencias.shared.domain.Ticket;
import com.adres.urgencias.shared.domain.TriageLevel;
import com.adres.urgencias.turn.application.WaitingTicket;
import com.adres.urgencias.turn.domain.Patient;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;


/**
 * Persistence layer against a real PostgreSQL with the Flyway migrations applied (ADR-0010).
 * Covers REQ-04, CON-TRG-02, CON-TRG-03, BR-TRG-04 and REQ-10.
 */
@SpringBootTest
@Import(EmbeddedPostgresConfiguration.class)
class PersistenceIntegrationTest {

    private static final int CONCURRENT_REQUESTS = 8;

    @Autowired private TicketAssignmentService service;
    @Autowired private TicketCounterRepository counters;
    @Autowired private WaitLimitRepository waitLimits;
    @Autowired private JdbcClient jdbc;
    @Autowired private TransactionTemplate transaction;
    @Autowired private TicketRepository tickets;
    @Autowired private PatientRepository patients;

    @BeforeEach
    void cleanTables() {
        jdbc.sql("DELETE FROM ticket").update();
        jdbc.sql("DELETE FROM ticket_counter").update();
        jdbc.sql("DELETE FROM patient").update();
    }

    private long ticketId(String patientId) {
        return jdbc.sql("SELECT ticket_id FROM ticket WHERE patient_id = :patientId")
                .param("patientId", patientId)
                .query(Long.class)
                .single();
    }

    private LocalDateTime arrivalTime(long ticketId) {
        return jdbc.sql("SELECT arrival_time FROM ticket WHERE ticket_id = :id")
                .param("id", ticketId)
                .query(LocalDateTime.class)
                .single();
    }

    /** Only call it for a ticket that is already attended. */
    private LocalDateTime exitTime(long ticketId) {
        return jdbc.sql("SELECT exit_time FROM ticket WHERE ticket_id = :id")
                .param("id", ticketId)
                .query(LocalDateTime.class)
                .single();
    }

    // REQ-11, REQ-12: an attended ticket leaves the queue but keeps its row.
    @Test
    void attendedTicketLeavesTheQueueAndKeepsItsRow() {
        assign("P-1", 3);
        assign("P-2", 3);
        long id = ticketId("P-1");
        LocalDateTime attendedAt = arrivalTime(id).plusMinutes(10);

        assertTrue(tickets.markAttended(id, attendedAt));

        assertEquals(attendedAt, exitTime(id));
        assertEquals(
                List.of("T3-002"),
                service.listWaitingTickets().stream().map(WaitingTicket::ticketNumber).toList());
        assertEquals(2, ticketCount());
    }

    @Test
    void markingAnAttendedOrUnknownTicketChangesNothing() {
        assign("P-1", 3);
        long id = ticketId("P-1");
        LocalDateTime firstTime = arrivalTime(id).plusMinutes(10);
        assertTrue(tickets.markAttended(id, firstTime));

        assertFalse(tickets.markAttended(id, firstTime.plusMinutes(5)));
        assertFalse(tickets.markAttended(999_999L, firstTime));

        assertEquals(firstTime, exitTime(id));
    }

    @Test
    void exitTimeBeforeArrivalIsRejectedByTheSchemaAndTheTicketKeepsWaiting() {
        assign("P-1", 3);
        long id = ticketId("P-1");

        assertThrows(
                DataIntegrityViolationException.class,
                () -> tickets.markAttended(id, arrivalTime(id).minusMinutes(1)));

        assertEquals(1, service.listWaitingTickets().size());
    }

    @Test
    void invalidArgumentsAreRejectedWithDatosInvalidos() {
        assertThrows(InvalidDataException.class, () -> tickets.markAttended(0, LocalDateTime.now()));
        assertThrows(InvalidDataException.class, () -> tickets.markAttended(1, null));
    }

    // BR-TRG-06 only forbids two WAITING tickets: an attended patient can come back.
    @Test
    void attendedPatientCanGetANewTicket() {
        assign("P-1", 3);
        long id = ticketId("P-1");
        tickets.markAttended(id, arrivalTime(id).plusMinutes(10));

        TicketAssignmentResult second = assign("P-1", 3);

        assertEquals("T3-002", second.ticket().ticketNumber());
        assertEquals(1, second.ticket().position());
    }
    private TicketAssignmentResult assign(String patientId, int level) {
        return service.assignTicket(patientId, "79456123", "Jorge", "Castaño", level);
    }

    private int lastNumber(LocalDate date, int level) {
        return jdbc.sql(
                        "SELECT COALESCE(MAX(last_number), 0) FROM ticket_counter"
                                + " WHERE ticket_date = :date AND level = :level")
                .param("date", date)
                .param("level", level)
                .query(Integer.class)
                .single();
    }

    private int ticketCount() {
        return jdbc.sql("SELECT COUNT(*) FROM ticket").query(Integer.class).single();
    }

    // CON-TRG-03: the queue and the numbering are in the database, not in memory.
    @Test
    void queueAndCounterAreReadFromTheDatabaseInQueueOrder() {
        assign("P-1", 4);
        assign("P-2", 3);
        assign("P-3", 3);
        assign("P-4", 2);

        List<WaitingTicket> waiting = service.listWaitingTickets();

        assertEquals(
                List.of("T2-001", "T3-001", "T3-002", "T4-001"),
                waiting.stream().map(WaitingTicket::ticketNumber).toList());
        assertEquals(2, lastNumber(waiting.get(1).ticketDate(), 3));
    }

    // BR-TRG-04: numbering restarts each day, same day continues.
    @Test
    void counterRestartsEachDayAndContinuesWithinTheDay() {
        LocalDate day = LocalDate.of(2026, 11, 12);

        assertEquals(1, counters.nextNumber(day, TriageLevel.LEVEL_3));
        assertEquals(2, counters.nextNumber(day, TriageLevel.LEVEL_3));
        assertEquals(1, counters.nextNumber(day, TriageLevel.LEVEL_4));
        assertEquals(1, counters.nextNumber(day.plusDays(1), TriageLevel.LEVEL_3));
    }

    // Contract 02 v2 section 3, postcondition 4: a rolled-back assignment consumes no number.
    @Test
    void rolledBackTransactionDoesNotConsumeANumber() {
        LocalDate day = LocalDate.of(2026, 11, 12);

        assertThrows(
                IllegalStateException.class,
                () ->
                        transaction.executeWithoutResult(
                                status -> {
                                    counters.nextNumber(day, TriageLevel.LEVEL_3);
                                    throw new IllegalStateException("force rollback");
                                }));

        assertEquals(0, lastNumber(day, 3));
    }

    // REQ-04 scenario 4: duplicate rejected, counter and queue untouched.
    @Test
    void duplicatePatientLeavesCounterAndTicketsUntouched() {
        TicketAssignmentResult first = assign("P-1", 3);

        assertThrows(DuplicatePatientException.class, () -> assign("P-1", 3));

        assertEquals(1, ticketCount());
        assertEquals(1, lastNumber(service.listWaitingTickets().get(0).ticketDate(), 3));
        assertEquals("T3-001", first.ticket().ticketNumber());
    }

    // Two simultaneous requests for the same patient: one ticket, one PACIENTE_DUPLICADO.
    @Test
    void concurrentRequestsForTheSamePatientCreateOneTicket() throws Exception {
        List<Callable<Object>> requests = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            requests.add(() -> assign("P-SAME", 3));
        }

        List<Object> outcomes = runConcurrently(requests);

        assertEquals(1, outcomes.stream().filter(o -> o instanceof TicketAssignmentResult).count());
        assertEquals(
                1, outcomes.stream().filter(o -> o instanceof DuplicatePatientException).count());
        assertEquals(1, ticketCount());
    }

    // CON-TRG-02: concurrent requests of one level get distinct numbers and positions.
    @Test
    void concurrentRequestsOfOneLevelGetDistinctNumbersAndPositions() throws Exception {
        List<Callable<Object>> requests = new ArrayList<>();
        for (int i = 0; i < CONCURRENT_REQUESTS; i++) {
            String patientId = "P-" + i;
            requests.add(() -> assign(patientId, 3));
        }

        runConcurrently(requests);

        List<WaitingTicket> waiting = service.listWaitingTickets();
        assertEquals(CONCURRENT_REQUESTS, waiting.size());
        assertEquals(
                CONCURRENT_REQUESTS,
                waiting.stream().map(WaitingTicket::ticketNumber).distinct().count());
        assertEquals(
                List.of(1, 2, 3, 4, 5, 6, 7, 8),
                waiting.stream().map(WaitingTicket::position).toList());
    }
        // Several attendants call for the same ticket at once: only one succeeds, the rest get false.
    @Test
    void concurrentAttendanceOfTheSameTicketSucceedsOnlyOnce() throws Exception {
        assign("P-1", 3);
        long id = ticketId("P-1");
        LocalDateTime arrival = arrivalTime(id);
        List<LocalDateTime> candidates = new ArrayList<>();
        List<Callable<Object>> calls = new ArrayList<>();
        for (int i = 1; i <= 4; i++) {
            LocalDateTime attendedAt = arrival.plusMinutes(i);
            candidates.add(attendedAt);
            calls.add(() -> tickets.markAttended(id, attendedAt));
        }

        List<Object> outcomes = runConcurrently(calls);

        assertEquals(1, outcomes.stream().filter(Boolean.TRUE::equals).count());
        assertEquals(3, outcomes.stream().filter(Boolean.FALSE::equals).count());
        assertTrue(candidates.contains(exitTime(id)));
        assertTrue(service.listWaitingTickets().isEmpty());
    }

    // REQ-10: limits come from wait_limit (defaults of migration V3); the schema guards them.
    @Test
    void waitLimitsAreReadFromTheDatabaseAndTheSchemaRejectsNonPositiveValues() {
        assertEquals(Duration.ofMinutes(30), waitLimits.findLimit(TriageLevel.LEVEL_2));
        assertEquals(Duration.ofMinutes(240), waitLimits.findLimit(TriageLevel.LEVEL_5));

        waitLimits.saveLimit(TriageLevel.LEVEL_3, Duration.ofMinutes(45));
        assertEquals(Duration.ofMinutes(45), waitLimits.findLimit(TriageLevel.LEVEL_3));
        waitLimits.saveLimit(TriageLevel.LEVEL_3, Duration.ofMinutes(60));

        assertThrows(
                DataIntegrityViolationException.class,
                () -> waitLimits.saveLimit(TriageLevel.LEVEL_3, Duration.ZERO));
    }
    
    // REQ-04 scenario 2 / BR-TRG-03 / SCRUM-29.
    @Test
    void levelOnePatientIsPersistedWithoutTicketOrCounter() {
        TicketAssignmentResult result = assign("P-LEVEL-1", 1);

        assertTrue(result.isImmediateCare());
        assertNull(result.ticket());
        assertEquals(1, result.level());

        int storedLevel = jdbc.sql(
                        "SELECT triage_level FROM patient"
                                + " WHERE patient_id = :patientId")
                .param("patientId", "P-LEVEL-1")
                .query(Integer.class)
                .single();

        assertEquals(1, storedLevel);
        assertEquals(0, ticketCount());

        int counterCount = jdbc.sql(
                        "SELECT COUNT(*) FROM ticket_counter")
                .query(Integer.class)
                .single();

        assertEquals(0, counterCount);
        assertTrue(service.listWaitingTickets().isEmpty());
    }
    // ADR-0009: direct repository save translates uq_ticket_waiting_patient into DuplicatePatientException
    // and rejects tickets that already have an id (insert-only contract).
    @Test
    void ticketRepositoryTranslatesWaitingDuplicateAndRejectsExistingId() {
        LocalDate day = LocalDate.of(2026, 11, 12);
        LocalDateTime arrival = LocalDateTime.of(2026, 11, 12, 10, 0);
        patients.save(new Patient("P-DUP", "79456123", "Jorge", "Castano", TriageLevel.LEVEL_3, arrival));

        Ticket saved =
                tickets.save(
                        new Ticket(
                                null,
                                day,
                                "T3-001",
                                "P-DUP",
                                arrival,
                                TriageLevel.LEVEL_3,
                                1,
                                null));

        assertThrows(
                DuplicatePatientException.class,
                () ->
                        tickets.save(
                                new Ticket(
                                        null,
                                        day,
                                        "T3-002",
                                        "P-DUP",
                                        arrival.plusMinutes(1),
                                        TriageLevel.LEVEL_3,
                                        2,
                                        null)));
        Ticket modifiedCopy =
                new Ticket(
                        saved.getTicketId().orElseThrow(),
                        day,
                        "T3-999",
                        "P-DUP",
                        arrival,
                        TriageLevel.LEVEL_2,
                        99,
                        null);
        assertThrows(InvalidDataException.class, () -> tickets.save(modifiedCopy));

        List<Ticket> waiting = tickets.findWaitingOrdered();
        assertEquals(1, waiting.size());
        Ticket persisted = waiting.get(0);
        assertEquals(saved.getTicketId(), persisted.getTicketId());
        assertEquals("T3-001", persisted.getTicketNumber());
        assertEquals(TriageLevel.LEVEL_3, persisted.getLevel());
        assertEquals(1, persisted.getPosition());
        assertTrue(persisted.isWaiting());
        assertEquals(1, ticketCount());
    }

    // ADR-0009: patient upsert keeps original created_at while updating mutable fields.
    @Test
    void patientUpsertPreservesCreatedAtAndUpdatesMutableFields() {
        LocalDateTime originalCreatedAt = LocalDateTime.of(2026, 11, 12, 9, 30);
        patients.save(
                new Patient(
                        "P-UPSERT",
                        "101010",
                        "Ana",
                        "Gomez",
                        TriageLevel.LEVEL_4,
                        originalCreatedAt));

        patients.save(
                new Patient(
                        "P-UPSERT",
                        "202020",
                        "Ana Maria",
                        "Gomez Perez",
                        TriageLevel.LEVEL_2,
                        originalCreatedAt.plusHours(3)));

        var row =
                jdbc.sql(
                                "SELECT document, first_name, last_name, triage_level, created_at"
                                        + " FROM patient WHERE patient_id = :id")
                        .param("id", "P-UPSERT")
                        .query()
                        .singleRow();

        assertEquals("202020", row.get("document"));
        assertEquals("Ana Maria", row.get("first_name"));
        assertEquals("Gomez Perez", row.get("last_name"));
        assertEquals(2, row.get("triage_level"));
        assertEquals(
                originalCreatedAt,
                ((java.sql.Timestamp) row.get("created_at")).toLocalDateTime());
    }

    /** Runs the calls at the same time; returns each result or the exception it threw. */
    private static List<Object> runConcurrently(List<Callable<Object>> calls) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(calls.size());
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Object>> futures = new ArrayList<>();
            for (Callable<Object> call : calls) {
                futures.add(
                        executor.submit(
                                () -> {
                                    start.await();
                                    return call.call();
                                }));
            }
            start.countDown();
            List<Object> outcomes = new ArrayList<>();
            for (Future<Object> future : futures) {
                try {
                    outcomes.add(future.get());
                } catch (ExecutionException e) {
                    outcomes.add(e.getCause());
                }
            }
            return outcomes;
        } finally {
            executor.shutdownNow();
        }
    }
}
