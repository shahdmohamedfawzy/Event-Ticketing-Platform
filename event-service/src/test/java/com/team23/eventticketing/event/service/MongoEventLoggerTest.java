package com.team23.eventticketing.event.service;

import com.team23.eventticketing.event.observer.EventActivityEvent;
import com.team23.eventticketing.event.observer.MongoEventLogger;
import com.team23.eventticketing.observer.MongoEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.mongodb.core.MongoTemplate;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class MongoEventLoggerTest {

    @Mock
    private MongoTemplate mongoTemplate;

    @InjectMocks
    private MongoEventLogger mongoEventLogger;

    @Captor
    private ArgumentCaptor<MongoEvent> eventCaptor;

    @Test
    void onEvent_ShouldSaveEventActivityEventToMongo() {
        // --- SETUP ---
        String eventAction = "DASHBOARD_VIEWED";
        Map<String, Object> payload = new HashMap<>();
        payload.put("eventId", 100L);
        payload.put("userId", 5L);

        // --- ACTION ---
        mongoEventLogger.onEvent(eventAction, payload);

        // --- VERIFY ---
        // 1. Verify that save was called exactly once
        verify(mongoTemplate, times(1)).save(eventCaptor.capture());

        // 2. Catch the object that was being saved
        MongoEvent savedEvent = eventCaptor.getValue();

        // 3. ASSERTION CRITICAL FOR TC50: Must be EventActivityEvent (so it goes to 'event_events' collection)
        assertTrue(savedEvent instanceof EventActivityEvent,
                "Logger must save an EventActivityEvent to hit the correct collection");

        EventActivityEvent activityEvent = (EventActivityEvent) savedEvent;

        // 4. Verify the data mapped correctly
        assertEquals("DASHBOARD_VIEWED", activityEvent.getAction());
        assertEquals(100L, activityEvent.getEventId());
        assertNotNull(activityEvent.getTimestamp());
        assertEquals(5L, activityEvent.getDetails().get("userId"));
    }

    @Test
    void onEvent_ShouldHandleNonMapPayloadSafely() {
        // --- SETUP ---
        String eventAction = "SYSTEM_STARTUP";
        String simplePayload = "Just a string message";

        // --- ACTION ---
        mongoEventLogger.onEvent(eventAction, simplePayload);

        // --- VERIFY ---
        verify(mongoTemplate, times(1)).save(eventCaptor.capture());
        EventActivityEvent savedEvent = (EventActivityEvent) eventCaptor.getValue();

        assertEquals("SYSTEM_STARTUP", savedEvent.getAction());
        assertEquals("Just a string message", savedEvent.getDetails().get("payload"));
    }
}