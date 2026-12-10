package com.adres.urgencias.persistence.queue.repository;

import com.adres.urgencias.shared.domain.Ticket;
import com.adres.urgencias.shared.domain.TriageLevel;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Storage of the tickets (table {@code ticket}). The waiting tickets of a level, ordered by
 * position, are its queue (REQ-04, BR-TRG-02).
 */
public interface TicketRepository {

    /** Tells whether the patient has a ticket that has not been retired yet. */
    boolean existsWaitingForPatient(String patientId);

    /** Position a new ticket takes at the end of the level: highest waiting position plus one. */
    int nextPosition(TriageLevel level);

    /**
     * Inserts the ticket and returns it with its generated id.
     *
     * @throws com.adres.urgencias.shared.domain.InvalidDataException if {@code ticket} already has
     *     an assigned id (insert-only contract)
     * @throws com.adres.urgencias.shared.domain.DuplicatePatientException if the patient already
     *     has a waiting ticket (concurrent request)
     */
    Ticket save(Ticket ticket);

    /** Waiting tickets: most urgent level first, then by position. */
    List<Ticket> findWaitingOrdered();

    /**
     * Marks a waiting ticket as attended by storing its exit time: the ticket leaves the queue and
     * keeps its row, so the real wait time can be computed (REQ-11, REQ-12).
     *
     * @return true if the ticket was waiting and is now attended; false if it does not exist or
     *     was already attended (nothing is changed in that case)
     * @throws com.adres.urgencias.shared.domain.InvalidDataException if the id is not positive or
     *     the time is null
     * @throws org.springframework.dao.DataIntegrityViolationException if {@code attendedAt} is
     *     before the arrival time (constraint ck_ticket_exit_not_before_arrival)
     */
    boolean markAttended(long ticketId, LocalDateTime attendedAt);
}
