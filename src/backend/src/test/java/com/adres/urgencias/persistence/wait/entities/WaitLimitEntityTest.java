package com.adres.urgencias.persistence.wait.entities;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.adres.urgencias.shared.domain.TriageLevel;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class WaitLimitEntityTest {

    // REQ-10: limits are stored in minutes.
    @Test
    void convertsTheLimitToMinutesAndBack() {
        WaitLimitEntity entity =
                WaitLimitEntity.from(TriageLevel.LEVEL_3, Duration.ofMinutes(45));

        assertEquals(new WaitLimitEntity(3, 45), entity);
        assertEquals(Duration.ofMinutes(45), entity.limit());
    }
}
