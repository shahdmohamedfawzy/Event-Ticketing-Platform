package com.team23.eventticketing.booking.adapter;

import com.team23.eventticketing.booking.model.EventNode;
import org.neo4j.driver.Record;
import org.springframework.stereotype.Component;

/**
 * Adapter (DP-7, §3.8) for converting raw Neo4j {@link Record}s — produced by
 * custom Cypher queries against the recommendation graph — into the
 * booking-service's domain {@link EventNode} object. Adapter has a single
 * {@code adapt} method per §3.8; no universal Entity-DTO base type is used.
 *
 * <p>Spring Data Neo4j returns mapped {@code @Node} entities directly when a
 * repository method's return type is the entity. This adapter is for the
 * fallback path where a custom Cypher query yields raw Records (e.g. a
 * recommendation traversal that aggregates score alongside event properties).
 */
@Component
public class Neo4jRecordAdapter {

    public EventNode adapt(Record source) {
        if (source == null) return null;

        Long eventId = source.containsKey("eventId") && !source.get("eventId").isNull()
                ? source.get("eventId").asLong()
                : null;
        String name = source.containsKey("name") && !source.get("name").isNull()
                ? source.get("name").asString()
                : null;
        String category = source.containsKey("category") && !source.get("category").isNull()
                ? source.get("category").asString()
                : null;

        return new EventNode(eventId, name, category);
    }
}
