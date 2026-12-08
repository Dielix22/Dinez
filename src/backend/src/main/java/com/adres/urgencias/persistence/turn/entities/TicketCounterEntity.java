package com.adres.urgencias.persistence.turn.entities;

import java.time.LocalDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/** Row of table {@code ticket_counter}: last number issued for a level on a day (CON-TRG-02). */
@Table("ticket_counter")
public record TicketCounterEntity(@Id Key id, int lastNumber) {

    /** Composite primary key; its components are columns of the same table. */
    public record Key(LocalDate ticketDate, int level) {}
}
