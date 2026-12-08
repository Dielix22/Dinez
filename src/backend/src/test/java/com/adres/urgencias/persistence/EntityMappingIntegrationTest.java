package com.adres.urgencias.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.adres.urgencias.persistence.queue.entities.LevelQueueEntity;
import com.adres.urgencias.persistence.queue.entities.TicketEntity;
import com.adres.urgencias.persistence.turn.entities.PatientEntity;
import com.adres.urgencias.persistence.turn.entities.TicketCounterEntity;
import com.adres.urgencias.persistence.wait.entities.TriageLevelEntity;
import com.adres.urgencias.persistence.wait.entities.WaitLimitEntity;
import com.adres.urgencias.shared.domain.TriageLevel;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Comparator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.jdbc.core.JdbcAggregateTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * The Spring Data JDBC mapping of the entities matches the schema of the migrations, so that
 * repositories can be built on them. Skipped when Docker is not available.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@Import(PostgresContainerConfiguration.class)
class EntityMappingIntegrationTest {

    private static final LocalDateTime ARRIVAL = LocalDateTime.of(2026, 11, 12, 8, 30);

    @Autowired private JdbcAggregateTemplate aggregates;
    @Autowired private JdbcClient jdbc;

    @BeforeEach
    void cleanTables() {
        jdbc.sql("DELETE FROM ticket").update();
        jdbc.sql("DELETE FROM ticket_counter").update();
        jdbc.sql("DELETE FROM patient").update();
    }

    @Test
    void patientAndTicketEntitiesAreWrittenAndReadBack() {
        PatientEntity patient =
                new PatientEntity("P-1", "79456123", "Jorge", "Castaño", 3, ARRIVAL);
        aggregates.insert(patient);

        TicketEntity ticket =
                aggregates.insert(
                        new TicketEntity(
                                null,
                                ARRIVAL.toLocalDate(),
                                "T3-001",
                                "P-1",
                                ARRIVAL,
                                3,
                                1,
                                null));

        assertEquals(patient, aggregates.findById("P-1", PatientEntity.class));
        assertEquals(ticket, aggregates.findById(ticket.ticketId(), TicketEntity.class));
    }

    // CON-TRG-02: the counter is identified by day and level.
    @Test
    void ticketCounterEntityUsesItsCompositeKey() {
        TicketCounterEntity.Key key = new TicketCounterEntity.Key(LocalDate.of(2026, 11, 12), 3);
        TicketCounterEntity counter = new TicketCounterEntity(key, 7);

        aggregates.insert(counter);

        assertEquals(counter, aggregates.findById(key, TicketCounterEntity.class));
    }

    // BR-TRG-03: the five levels of migration V2 are the ones of the enum.
    @Test
    void triageLevelEntityReadsTheReferenceData() {
        assertEquals(
                Arrays.stream(TriageLevel.values())
                        .map(level -> new TriageLevelEntity(level.getLevel(), level.name()))
                        .toList(),
                aggregates.findAll(TriageLevelEntity.class).stream()
                        .sorted(Comparator.comparingInt(TriageLevelEntity::level))
                        .toList());
    }

    // BR-TRG-03: only levels 2 to 5 have a queue.
    @Test
    void levelQueueEntityReadsTheReferenceData() {
        assertEquals(
                Arrays.stream(TriageLevel.values())
                        .filter(TriageLevel::hasQueue)
                        .map(level -> new LevelQueueEntity(level.getLevel()))
                        .toList(),
                aggregates.findAll(LevelQueueEntity.class).stream()
                        .sorted(Comparator.comparingInt(LevelQueueEntity::level))
                        .toList());
    }

    // REQ-10: default limits of migration V3.
    @Test
    void waitLimitEntityReadsTheReferenceData() {
        assertEquals(
                new WaitLimitEntity(2, 30), aggregates.findById(2, WaitLimitEntity.class));
    }
}
