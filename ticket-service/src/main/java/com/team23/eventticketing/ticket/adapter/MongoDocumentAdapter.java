package com.team23.eventticketing.ticket.adapter;

import com.team23.eventticketing.ticket.observer.TicketEvent;
import org.bson.Document;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

@Component
public class MongoDocumentAdapter implements RecordAdapter<Document, TicketEvent> {

    @Override
    public TicketEvent adapt(Document source) {
        Map<String, Object> params = new HashMap<>();

        if (source.get("ticketId") != null) {
            params.put("ticketId", source.get("ticketId").toString());
        }
        if (source.getString("action") != null) {
            params.put("action", source.getString("action"));
        }
        if (source.get("details") instanceof Map<?, ?> details) {
            details.forEach((k, v) -> params.put(k.toString(), v));
        }

        return new TicketEvent(params);
    }
}
