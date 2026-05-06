package com.team23.eventticketing.booking.adapter;

import com.team23.eventticketing.booking.observer.BookingEvent;
import org.bson.Document;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * Adapter (DP-7, §3.8) for converting raw MongoDB Documents from the
 * {@code booking_events} collection into the booking-service's domain
 * {@link BookingEvent} object. Adapter has a single {@code adapt} method
 * per §3.8; no universal Entity-DTO base type is used.
 */
@Component
public class MongoDocumentAdapter {

    public BookingEvent adapt(Document source) {
        if (source == null) return null;

        Map<String, Object> params = new HashMap<>();
        for (String key : source.keySet()) {
            params.put(key, source.get(key));
        }
        // Mongo uses _id for the ObjectId; surface it under the same "_id" key
        // so consumers that look it up still find it. BookingEvent's own id field
        // is auto-populated by Spring Data on save, so we leave it untouched here.
        return new BookingEvent(params);
    }
}
