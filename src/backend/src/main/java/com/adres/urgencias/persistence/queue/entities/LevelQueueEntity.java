package com.adres.urgencias.persistence.queue.entities;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/**
 * Row of table {@code level_queue}: a level that has a queue, 2 to 5 (BR-TRG-03). The waiting
 * tickets of the queue are rows of {@code ticket}.
 */
@Table("level_queue")
public record LevelQueueEntity(@Id int level) {}
