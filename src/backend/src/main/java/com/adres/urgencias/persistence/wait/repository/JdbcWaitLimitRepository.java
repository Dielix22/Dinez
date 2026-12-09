package com.adres.urgencias.persistence.wait.repository;

import com.adres.urgencias.persistence.wait.entities.WaitLimitEntity;
import com.adres.urgencias.shared.domain.TriageLevel;
import java.time.Duration;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.stereotype.Repository;

/** Spring Data JDBC implementation of {@link WaitLimitRepository}. */
@Repository
public class JdbcWaitLimitRepository implements WaitLimitRepository {

    private final SpringDataWaitLimitRepository repository;

    public JdbcWaitLimitRepository(SpringDataWaitLimitRepository repository) {
        this.repository = repository;
    }

    @Override
    public Duration findLimit(TriageLevel level) {
        return repository
                .findById(level.getLevel())
                .map(WaitLimitEntity::limit)
                .orElseThrow(() -> new EmptyResultDataAccessException(1));
    }

    @Override
    public void saveLimit(TriageLevel level, Duration limit) {
        repository.save(WaitLimitEntity.from(level, limit));
    }
}
