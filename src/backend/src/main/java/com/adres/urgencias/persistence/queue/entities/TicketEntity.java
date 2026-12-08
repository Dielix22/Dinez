package com.adres.urgencias.persistence.queue.entities;

import com.adres.urgencias.shared.domain.Ticket;
import com.adres.urgencias.shared.domain.TriageLevel;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/**
 * Row of table {@code ticket}. {@code ticketId} is null until the database generates it, and
 * {@code exitTime} is null while the ticket is waiting.
 */
@Table("ticket")
public record TicketEntity(
        @Id Long ticketId,
        LocalDate ticketDate,
        String ticketNumber,
        String patientId,
        LocalDateTime arrivalTime,
        int level,
        int position,
        LocalDateTime exitTime) {

    public static TicketEntity from(Ticket ticket) {
        return new TicketEntity(
                ticket.getTicketId().orElse(null),
                ticket.getTicketDate(),
                ticket.getTicketNumber(),
                ticket.getPatientId(),
                ticket.getArrivalTime(),
                ticket.getLevel().getLevel(),
                ticket.getPosition(),
                ticket.getExitTime().orElse(null));
    }

    public Ticket toTicket() {
        return new Ticket(
                ticketId,
                ticketDate,
                ticketNumber,
                patientId,
                arrivalTime,
                TriageLevel.fromValue(level),
                position,
                exitTime);
    }
}
