
package com.adres.urgencias.service.queue;

import com.adres.urgencias.persistence.queue.repository.TicketRepository;
import com.adres.urgencias.service.wait.WaitTimeManager;
import com.adres.urgencias.shared.domain.DuplicatePatientException;
import com.adres.urgencias.shared.domain.InvalidDataException;
import com.adres.urgencias.shared.domain.Ticket;
import com.adres.urgencias.shared.domain.TriageLevel;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

/**
 * Facade over the per-level priority queues and queue positions
 * (REQ-04, REQ-05, REQ-11, REQ-12, BR-TRG-02).
 * It keeps no queue state: the queue of a level is the set of its
 * waiting tickets in storage, ordered by position.
 */
public class PriorityQueueManager {

  private static final int MAX_RETIRE_ATTEMPTS = 3;

  private final TicketRepository tickets;
  private final WaitTimeManager waitTimeManager;
  private final Clock clock;

  public PriorityQueueManager(
    TicketRepository tickets,
    WaitTimeManager waitTimeManager,
    Clock clock) {

    if (tickets == null || waitTimeManager == null || clock == null) {
      throw new InvalidDataException(
        "TicketRepository, WaitTimeManager and Clock must not be null");
    }

    this.tickets = tickets;
    this.waitTimeManager = waitTimeManager;
    this.clock = clock;
  }

  /**
   * Verifies the patient is not already waiting and stores the
   * ticket at the end of its level (REQ-04, BR-TRG-02).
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
   * Selects and retires the next waiting patient according to
   * REQ-11, REQ-12 and BR-TRG-02.
   *
   * @return the retired ticket, or an empty result if no
   *         patients are waiting
   */
  public Optional<Ticket> nextPatient() {
    int attempts = 0;

    while (true) {
      List<Ticket> waitingTickets = tickets.findWaitingOrdered();

      if (waitingTickets.isEmpty()) {
        return Optional.empty();
      }

      if (attempts >= MAX_RETIRE_ATTEMPTS) {
        throw new IllegalStateException(
          "Unable to retire the next ticket after concurrent changes");
      }

      LocalDateTime now = LocalDateTime.now(clock);
      Ticket selected = selectNextTicket(waitingTickets, now);

      long ticketId = selected.getTicketId()
        .orElseThrow(() -> new IllegalStateException(
          "Waiting ticket must have a stored ID"));

      if (tickets.markAttended(ticketId, now)) {
        if (selected.isWaiting()) {
          selected.retire(now);
        }

        return Optional.of(selected);
      }

      // Another request may have retired this ticket.
      // Reload the queue before attempting another selection.
      attempts++;
    }
  }

  /**
   * Selects the first ticket of the most urgent level, unless
   * another level has a ticket with a greater exceeded wait time.
   *
   * Equal exceeded wait times preserve the repository order,
   * preferring the most urgent triage level.
   */
  private Ticket selectNextTicket(
    List<Ticket> waitingTickets,
    LocalDateTime now) {

    Ticket selected = waitingTickets.getFirst();
    Duration maxExcess = Duration.ZERO;

    EnumSet<TriageLevel> checkedLevels =
      EnumSet.noneOf(TriageLevel.class);

    for (Ticket ticket : waitingTickets) {
      TriageLevel level = ticket.getLevel();

      // Only evaluate the first waiting ticket of each level.
      if (!checkedLevels.add(level)) {
        continue;
      }

      Duration limit = waitTimeManager.getLimit(level);

      if (ticket.hasExceededLimit(limit, now)) {
        Duration waitingTime =
          Duration.between(ticket.getArrivalTime(), now);

        Duration excess = waitingTime.minus(limit);

        if (excess.compareTo(maxExcess) > 0) {
          maxExcess = excess;
          selected = ticket;
        }
      }
    }
    return selected;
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

