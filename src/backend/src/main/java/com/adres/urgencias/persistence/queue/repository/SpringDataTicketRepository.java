package com.adres.urgencias.persistence.queue.repository;

import com.adres.urgencias.persistence.queue.entities.TicketEntity;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

/** Spring Data JDBC repository for {@link TicketEntity}. */
interface SpringDataTicketRepository extends CrudRepository<TicketEntity, Long> {

    boolean existsByPatientIdAndExitTimeIsNull(String patientId);

    List<TicketEntity> findByExitTimeIsNullOrderByLevelAscPositionAsc();

    @Query(
            """
            SELECT COALESCE(MAX(position), 0) + 1 FROM ticket
             WHERE level = :level AND exit_time IS NULL
            """)
    int nextPosition(@Param("level") int level);

    @Modifying
    @Query(
            """
            UPDATE ticket
               SET exit_time = :attendedAt
             WHERE ticket_id = :ticketId AND exit_time IS NULL
            """)
    int markAttended(
            @Param("ticketId") long ticketId, @Param("attendedAt") LocalDateTime attendedAt);
}
