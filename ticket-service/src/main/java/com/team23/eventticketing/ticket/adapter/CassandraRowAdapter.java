package com.team23.eventticketing.ticket.adapter;

import com.datastax.oss.driver.api.core.cql.Row;
import com.team23.eventticketing.ticket.model.TicketScanEvent;
import com.team23.eventticketing.ticket.model.TicketScanEventKey;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class CassandraRowAdapter implements RecordAdapter<Row, TicketScanEvent> {

    @Override
    public TicketScanEvent adapt(Row source) {
        Long ticketId = source.getLong("ticket_id");
        Instant timestamp = source.getInstant("timestamp");

        TicketScanEventKey key = new TicketScanEventKey(ticketId, timestamp);

        return new TicketScanEvent(
                key,
                source.getString("scan_type"),
                source.getString("attendee_name"),
                source.getString("gate"),
                source.getString("section"),
                source.getString("seat_number"),
                source.getString("notes")
        );
    }
}
