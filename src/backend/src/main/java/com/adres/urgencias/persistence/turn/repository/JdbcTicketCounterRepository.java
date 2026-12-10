package com.adres.urgencias.persistence.turn.repository;

import com.adres.urgencias.shared.domain.TriageLevel;
import java.time.LocalDate;
import org.springframework.stereotype.Repository;

/** Spring Data JDBC implementation of {@link TicketCounterRepository}. */
@Repository
public class JdbcTicketCounterRepository implements TicketCounterRepository {

    private final SpringDataTicketCounterRepository repository;

    public JdbcTicketCounterRepository(SpringDataTicketCounterRepository repository) {
        this.repository = repository;
    }

    @Override
    public int nextNumber(LocalDate date, TriageLevel level) {
        // The upsert locks the (day, level) row until the transaction ends (ADR-0009).
        return repository.nextNumber(date, level.getLevel());
    }
}
