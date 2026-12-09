package com.adres.urgencias.persistence.turn.entities;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.adres.urgencias.shared.domain.TriageLevel;
import com.adres.urgencias.turn.domain.Patient;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class PatientEntityTest {

    private static final LocalDateTime CREATED = LocalDateTime.of(2026, 11, 12, 8, 30);

    // REQ-04: level 1 patients are stored too, even if they get no ticket.
    @Test
    void storesTheTriageLevelAsANumber() {
        Patient patient =
                new Patient("P-1", "79456123", "Jorge", "Castaño", TriageLevel.LEVEL_1, CREATED);

        PatientEntity entity = PatientEntity.from(patient);

        assertEquals(
                new PatientEntity("P-1", "79456123", "Jorge", "Castaño", 1, CREATED), entity);
    }
}
