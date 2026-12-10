package com.adres.urgencias.persistence.turn.repository;

import com.adres.urgencias.persistence.turn.entities.PatientEntity;
import com.adres.urgencias.turn.domain.Patient;
import org.springframework.stereotype.Repository;

/** Spring Data JDBC implementation of {@link PatientRepository}. */
@Repository
public class JdbcPatientRepository implements PatientRepository {

    private final SpringDataPatientRepository repository;

    public JdbcPatientRepository(SpringDataPatientRepository repository) {
        this.repository = repository;
    }

    @Override
    public void save(Patient patient) {
        // created_at is kept from the first time the module saw the patient (ADR-0009).
        PatientEntity entity = PatientEntity.from(patient);
        repository.upsert(
                entity.patientId(),
                entity.document(),
                entity.firstName(),
                entity.lastName(),
                entity.triageLevel(),
                entity.createdAt());
    }
}
