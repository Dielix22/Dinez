package com.adres.urgencias.persistence.turn.repository;

import com.adres.urgencias.persistence.turn.entities.TicketCounterEntity;
import java.time.LocalDate;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

/** Spring Data JDBC repository for {@link TicketCounterEntity}. */
interface SpringDataTicketCounterRepository
        extends CrudRepository<TicketCounterEntity, TicketCounterEntity.Key> {

    @Query(
            """
            INSERT INTO ticket_counter (ticket_date, level, last_number)
            VALUES (:ticketDate, :level, 1)
            ON CONFLICT (ticket_date, level) DO UPDATE
               SET last_number = ticket_counter.last_number + 1
            RETURNING last_number
            """)
    int nextNumber(@Param("ticketDate") LocalDate ticketDate, @Param("level") int level);
}
