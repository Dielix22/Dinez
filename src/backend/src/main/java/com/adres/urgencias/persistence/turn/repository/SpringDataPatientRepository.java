package com.adres.urgencias.persistence.turn.repository;

import com.adres.urgencias.persistence.turn.entities.PatientEntity;
import java.time.LocalDateTime;
import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

/** Spring Data JDBC repository for {@link PatientEntity}. */
interface SpringDataPatientRepository extends CrudRepository<PatientEntity, String> {

    @Modifying
    @Query(
            """
            INSERT INTO patient
                (patient_id, document, first_name, last_name, triage_level, created_at)
            VALUES
                (:patientId, :document, :firstName, :lastName, :triageLevel, :createdAt)
            ON CONFLICT (patient_id) DO UPDATE
               SET document = EXCLUDED.document,
                   first_name = EXCLUDED.first_name,
                   last_name = EXCLUDED.last_name,
                   triage_level = EXCLUDED.triage_level
            """)
    void upsert(
            @Param("patientId") String patientId,
            @Param("document") String document,
            @Param("firstName") String firstName,
            @Param("lastName") String lastName,
            @Param("triageLevel") int triageLevel,
            @Param("createdAt") LocalDateTime createdAt);
}
