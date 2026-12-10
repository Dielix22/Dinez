package com.adres.urgencias.persistence.queue.repository;

import com.adres.urgencias.persistence.queue.entities.TicketEntity;
import com.adres.urgencias.shared.domain.DuplicatePatientException;
import com.adres.urgencias.shared.domain.InvalidDataException;
import com.adres.urgencias.shared.domain.Ticket;
import com.adres.urgencias.shared.domain.TriageLevel;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.relational.core.conversion.DbActionExecutionException;
import org.springframework.stereotype.Repository;

/** Spring Data JDBC implementation of {@link TicketRepository}. */
@Repository
public class JdbcTicketRepository implements TicketRepository {

    private static final String WAITING_PATIENT_INDEX = "uq_ticket_waiting_patient";

    private final SpringDataTicketRepository repository;

    public JdbcTicketRepository(SpringDataTicketRepository repository) {
        this.repository = repository;
    }

    @Override
    public boolean existsWaitingForPatient(String patientId) {
        return repository.existsByPatientIdAndExitTimeIsNull(patientId);
    }

    @Override
    public int nextPosition(TriageLevel level) {
        return repository.nextPosition(level.getLevel());
    }

    @Override
    public Ticket save(Ticket ticket) {
        if (ticket.getTicketId().isPresent()) {
            throw new InvalidDataException("Cannot insert a ticket that already has an id");
        }
        try {
            return repository.save(TicketEntity.from(ticket)).toTicket();
        } catch (DbActionExecutionException e) {
            if (isWaitingPatientDuplicate(e.getCause())) {
                throw new DuplicatePatientException(ticket.getPatientId());
            }
            throw e;
        } catch (DuplicateKeyException e) {
            if (isWaitingPatientDuplicate(e)) {
                throw new DuplicatePatientException(ticket.getPatientId());
            }
            throw e;
        }
    }

    @Override
    public boolean markAttended(long ticketId, LocalDateTime attendedAt) {
        if (ticketId < 1) {
            throw new InvalidDataException("Ticket id must be positive");
        }
        if (attendedAt == null) {
            throw new InvalidDataException("Attended time must not be null");
        }
        // exit_time IS NULL: only a waiting ticket can be attended, so a second call changes nothing.
        return repository.markAttended(ticketId, attendedAt) == 1;
    }

    @Override
    public List<Ticket> findWaitingOrdered() {
        return repository.findByExitTimeIsNullOrderByLevelAscPositionAsc().stream()
                .map(TicketEntity::toTicket)
                .toList();
    }

    private static boolean isWaitingPatientDuplicate(Throwable cause) {
        return cause instanceof DuplicateKeyException
                && cause.getMessage() != null
                && cause.getMessage().contains(WAITING_PATIENT_INDEX);
    }
}
