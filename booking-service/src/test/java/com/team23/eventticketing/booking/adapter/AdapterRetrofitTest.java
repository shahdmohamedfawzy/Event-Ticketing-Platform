package com.team23.eventticketing.booking.adapter;

import com.team23.eventticketing.booking.dto.BookingAnalyticsDTO;
import com.team23.eventticketing.booking.model.EventNode;
import com.team23.eventticketing.booking.observer.BookingEvent;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.neo4j.driver.Record;
import org.neo4j.driver.Value;
import org.neo4j.driver.Values;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Mirrors MS2 §3.8 grader-style reflection checks: each adapter for each
 * NoSQL source used by booking-service must exist with an {@code adapt(...)}
 * method whose return type is the service's domain DTO.
 */
class AdapterRetrofitTest {

    @Test
    void mongoDocumentAdapterExistsAndAdaptsToBookingEvent() throws Exception {
        assertHasAdapt(MongoDocumentAdapter.class, BookingEvent.class);

        Document doc = new Document();
        doc.put("action", "BOOKING_CREATED");
        doc.put("bookingId", 42L);
        doc.put("source", "test");

        BookingEvent event = new MongoDocumentAdapter().adapt(doc);

        assertNotNull(event);
        assertEquals("BOOKING_CREATED", event.getAction());
        assertEquals(42L, event.getBookingId());
        assertNotNull(event.getDetails());
        assertEquals("test", event.getDetails().get("source"));
    }

    @Test
    void mongoDocumentAdapterReturnsNullForNullSource() {
        assertNull(new MongoDocumentAdapter().adapt(null));
    }

    @Test
    void neo4jRecordAdapterExistsAndAdaptsToEventNode() throws Exception {
        assertHasAdapt(Neo4jRecordAdapter.class, EventNode.class);

        Record record = mock(Record.class);
        Value eventIdValue = Values.value(7L);
        Value nameValue = Values.value("Cairo Jazz");
        Value categoryValue = Values.value("CONCERT");
        when(record.containsKey("eventId")).thenReturn(true);
        when(record.containsKey("name")).thenReturn(true);
        when(record.containsKey("category")).thenReturn(true);
        when(record.get("eventId")).thenReturn(eventIdValue);
        when(record.get("name")).thenReturn(nameValue);
        when(record.get("category")).thenReturn(categoryValue);

        EventNode node = new Neo4jRecordAdapter().adapt(record);

        assertNotNull(node);
        assertEquals(7L, node.getEventId());
        assertEquals("Cairo Jazz", node.getName());
        assertEquals("CONCERT", node.getCategory());
    }

    @Test
    void neo4jRecordAdapterReturnsNullForNullSource() {
        assertNull(new Neo4jRecordAdapter().adapt(null));
    }

    @Test
    void neo4jRecordAdapterTolerantOfMissingKeys() {
        Record record = mock(Record.class);
        when(record.containsKey("eventId")).thenReturn(false);
        when(record.containsKey("name")).thenReturn(false);
        when(record.containsKey("category")).thenReturn(false);

        EventNode node = new Neo4jRecordAdapter().adapt(record);

        assertNotNull(node);
        assertNull(node.getEventId());
        assertNull(node.getName());
        assertNull(node.getCategory());
    }

    @Test
    void analyticsObjectArrayAdapterExistsAndMapsRow() throws Exception {
        assertHasAdapt(BookingAnalyticsObjectArrayAdapter.class, BookingAnalyticsDTO.class);

        Object[] row = new Object[] { 10L, 7L, 2L, 1500.0 };
        BookingAnalyticsDTO dto = new BookingAnalyticsObjectArrayAdapter().adapt(row);

        assertNotNull(dto);
        assertEquals(10L, dto.getTotalBookings());
        assertEquals(7L, dto.getCompletedBookings());
        assertEquals(2L, dto.getCancelledBookings());
        assertEquals(1500.0, dto.getTotalRevenue());
        assertEquals(1500.0 / 7, dto.getAverageBookingAmount());
        assertEquals(70.0, dto.getCompletionRate());
    }

    @Test
    void analyticsObjectArrayAdapterHandlesEmptyData() {
        Object[] row = new Object[] { 0L, 0L, 0L, 0.0 };
        BookingAnalyticsDTO dto = new BookingAnalyticsObjectArrayAdapter().adapt(row);

        assertNotNull(dto);
        assertEquals(0L, dto.getTotalBookings());
        assertEquals(0.0, dto.getAverageBookingAmount(), "no division by zero on empty row");
        assertEquals(0.0, dto.getCompletionRate());
    }

    @Test
    void analyticsObjectArrayAdapterReturnsNullForNullRow() {
        assertNull(new BookingAnalyticsObjectArrayAdapter().adapt(null));
    }

    /**
     * §3.8 grader test (b): "assert each adapter has an adapt(...) method
     * whose return type matches the service's domain DTO."
     */
    private static void assertHasAdapt(Class<?> adapterClass, Class<?> expectedReturnType) throws Exception {
        Method match = null;
        for (Method m : adapterClass.getDeclaredMethods()) {
            if ("adapt".equals(m.getName()) && m.getParameterCount() == 1) {
                match = m;
                break;
            }
        }
        assertNotNull(match,
                adapterClass.getSimpleName() + " must declare an adapt(...) method");
        assertEquals(expectedReturnType, match.getReturnType(),
                adapterClass.getSimpleName() + ".adapt must return " + expectedReturnType.getSimpleName());
    }
}
