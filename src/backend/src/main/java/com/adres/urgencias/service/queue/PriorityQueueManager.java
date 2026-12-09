package com.adres.urgencias.service.queue;

import com.adres.urgencias.persistence.queue.repository.TicketRepository;
import com.adres.urgencias.service.wait.WaitTimeManager;
import com.adres.urgencias.shared.domain.DuplicatePatientException;
import com.adres.urgencias.shared.domain.InvalidDataException;
import com.adres.urgencias.shared.domain.Ticket;
import java.util.List;

/**
 * Facade over the per-level priority queues and queue positions (REQ-04, REQ-05, REQ-11,
 * BR-TRG-02). It keeps no state: the queue of a level is the set of its waiting tickets in
 * storage, ordered by position.
 */
public class PriorityQueueManager {

    private final TicketRepository tickets;
    private final WaitTimeManager waitTimeManager;

    public PriorityQueueManager(TicketRepository tickets, WaitTimeManager waitTimeManager) {
        if (tickets == null || waitTimeManager == null) {
            throw new InvalidDataException("TicketRepository and WaitTimeManager must not be null");
        }
        this.tickets = tickets;
        this.waitTimeManager = waitTimeManager;
    }

    /**
     * Verifies the patient is not already waiting and stores the ticket at the end of its level
     * (REQ-04, BR-TRG-02).
     *
     * @return the stored ticket, with its id
     */
    public Ticket addPatient(Ticket ticket) {
        if (ticket == null) {
            throw new InvalidDataException("Ticket must not be null");
        }
        if (patientExists(ticket.getPatientId())) {
            throw new DuplicatePatientException(ticket.getPatientId());
        }
        ticket.assignPosition(tickets.nextPosition(ticket.getLevel()));
        return tickets.save(ticket);
    }

    public boolean patientExists(String patientId) {
        if (patientId == null || patientId.isBlank()) {
            return false;
        }
        return tickets.existsWaitingForPatient(patientId);
    }

    /** Waiting tickets: most urgent level first, then order of arrival. */
    public List<Ticket> getOrderedList() {
        return tickets.findWaitingOrdered();
    }

    public WaitTimeManager getWaitTimeManager() {
        return waitTimeManager;
    }


/**
     * Dequeues the highest-priority waiting ticket in triage-level and arrival order (BR-TRG-02;
     * temporary SCRUM-30 before REQ-11 wait-limit override) and marks it as attended.
     *
     * @return the retired ticket, or empty if no patient is waiting
     */
    public java.util.Optional<Ticket> attendNext(java.time.LocalDateTime attendedAt) {
        if (attendedAt == null) {
            throw new InvalidDataException("Attended time must not be null");
        }
        for (Ticket candidate : tickets.findWaitingOrdered()) {
            long ticketId =
                    candidate
                            .getTicketId()
                            .orElseThrow(
                                    () ->
                                            new InvalidDataException(
                                                    "Waiting ticket must have a persisted id"));
            candidate.retire(attendedAt);
            if (tickets.markAttended(ticketId, attendedAt)) {
                return java.util.Optional.of(candidate);
            }
        }
        return java.util.Optional.empty();
    }
}