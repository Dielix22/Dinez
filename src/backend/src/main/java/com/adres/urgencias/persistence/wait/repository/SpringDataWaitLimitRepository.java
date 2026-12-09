package com.adres.urgencias.persistence.wait.repository;

import com.adres.urgencias.persistence.wait.entities.WaitLimitEntity;
import org.springframework.data.repository.CrudRepository;

/** Spring Data JDBC repository for {@link WaitLimitEntity}. */
interface SpringDataWaitLimitRepository extends CrudRepository<WaitLimitEntity, Integer> {}