package com.adres.urgencias.testsupport;

import com.adres.urgencias.persistence.queue.repository.TicketRepository;
import com.adres.urgencias.shared.domain.Ticket;
import com.adres.urgencias.shared.domain.TriageLevel;
import com.adres.urgencias.shared.domain.InvalidDataException;
import org.springframework.dao.DataIntegrityViolationException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Fake ticket storage for unit tests: no database. */
public class InMemoryTicketRepository implements TicketRepository {

    private final List<Ticket> tickets = new ArrayList<>();
    private long nextId = 1;

    @Override
    public boolean existsWaitingForPatient(String patientId) {
        return tickets.stream()
                .anyMatch(t -> t.isWaiting() && t.getPatientId().equals(patientId));
    }

    @Override
    public int nextPosition(TriageLevel level) {
        return tickets.stream()
                        .filter(t -> t.isWaiting() && t.getLevel() == level)
                        .mapToInt(Ticket::getPosition)
                        .max()
                        .orElse(0)
                + 1;
    }
    /**
     * Mirrors {@code JdbcTicketRepository.markAttended}: same argument checks, same result for an
     * unknown or already attended ticket (false), and the same exception the schema constraint
     * {@code ck_ticket_exit_not_before_arrival} produces when the time is before the arrival.
     */
    @Override
    public boolean markAttended(long ticketId, LocalDateTime attendedAt) {
        if (ticketId < 1) {
            throw new InvalidDataException("Ticket id must be positive");
        }
        if (attendedAt == null) {
            throw new InvalidDataException("Attended time must not be null");
        }
        return tickets.stream()
                .filter(t -> t.isWaiting() && t.getTicketId().filter(id -> id == ticketId).isPresent())
                .findFirst()
                .map(
                        t -> {
                            if (attendedAt.isBefore(t.getArrivalTime())) {
                                throw new DataIntegrityViolationException(
                                        "Exit time cannot be before arrival time");
                            }
                            t.retire(attendedAt);
                            return true;
                        })
                .orElse(false);
    }
    /** Mirrors {@code JdbcTicketRepository.save}: rejects tickets that already have an id. */
    @Override
    public Ticket save(Ticket ticket) {
        if (ticket.getTicketId().isPresent()) {
            throw new InvalidDataException("Cannot insert a ticket that already has an id");
        }
        Ticket stored =
                new Ticket(
                        nextId++,
                        ticket.getTicketDate(),
                        ticket.getTicketNumber(),
                        ticket.getPatientId(),
                        ticket.getArrivalTime(),
                        ticket.getLevel(),
                        ticket.getPosition(),
                        ticket.getExitTime().orElse(null));
        tickets.add(stored);
        return stored;
    }

    @Override
    public List<Ticket> findWaitingOrdered() {
        return tickets.stream()
                .filter(Ticket::isWaiting)
                .sorted(
                        Comparator.comparing((Ticket t) -> t.getLevel().getLevel())
                                .thenComparingInt(Ticket::getPosition))
                .toList();
    }

    public boolean isEmpty() {
        return tickets.isEmpty();
    }
}
