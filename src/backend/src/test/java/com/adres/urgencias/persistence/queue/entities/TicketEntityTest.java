package com.adres.urgencias.persistence.queue.entities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.adres.urgencias.shared.domain.InvalidDataException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class TicketEntityTest {

    private static final LocalDate DAY = LocalDate.of(2026, 11, 12);
    private static final LocalDateTime ARRIVAL = DAY.atTime(8, 30);

    @Test
    void keepsEveryValueThroughTheDomainObject() {
        TicketEntity attended =
                new TicketEntity(5L, DAY, "T3-001", "P-1", ARRIVAL, 3, 2, ARRIVAL.plusMinutes(10));

        TicketEntity converted = TicketEntity.from(attended.toTicket());

        assertEquals(attended, converted);
    }

    @Test
    void newWaitingTicketHasNoIdAndNoExitTime() {
        TicketEntity waiting = new TicketEntity(null, DAY, "T3-001", "P-1", ARRIVAL, 3, 1, null);

        TicketEntity converted = TicketEntity.from(waiting.toTicket());

        assertNull(converted.ticketId());
        assertNull(converted.exitTime());
    }

    // BR-TRG-03: level 1 has no queue, so such a row cannot become a ticket.
    @Test
    void rowOfALevelWithoutQueueIsRejected() {
        TicketEntity levelOne = new TicketEntity(1L, DAY, "T1-001", "P-1", ARRIVAL, 1, 1, null);

        assertThrows(InvalidDataException.class, levelOne::toTicket);
    }
}
