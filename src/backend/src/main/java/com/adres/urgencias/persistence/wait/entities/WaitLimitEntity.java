package com.adres.urgencias.persistence.wait.entities;

import com.adres.urgencias.shared.domain.TriageLevel;
import java.time.Duration;
import org.springframework.data.annotation.Id;
import org.springframework.data.domain.Persistable;
import org.springframework.data.relational.core.mapping.Table;

/** Row of table {@code wait_limit}: maximum wait of a level, stored in minutes (REQ-10). */
@Table("wait_limit")
public record WaitLimitEntity(@Id int level, int limitMinutes) implements Persistable<Integer> {

    public static WaitLimitEntity from(TriageLevel level, Duration limit) {
        return new WaitLimitEntity(level.getLevel(), Math.toIntExact(limit.toMinutes()));
    }

    public Duration limit() {
        return Duration.ofMinutes(limitMinutes);
    }

    @Override
    public Integer getId() {
        return level;
    }

    @Override
    public boolean isNew() {
        return false;
    }
}