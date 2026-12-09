package com.adres.urgencias.persistence.wait.entities;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/** Row of table {@code triage_level}: read-only reference data for levels 1 to 5 (BR-TRG-03). */
@Table("triage_level")
public record TriageLevelEntity(@Id int level, String name) {}
