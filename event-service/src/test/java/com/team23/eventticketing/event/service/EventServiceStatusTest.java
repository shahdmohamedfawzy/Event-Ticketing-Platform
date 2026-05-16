package com.team23.eventticketing.event.service;

import com.team23.eventticketing.contracts.events.EventStatusChangedEvent;
import com.team23.eventticketing.contracts.feign.BookingServiceClient;
import com.team23.eventticketing.event.config.CacheUtils;
import com.team23.eventticketing.event.model.Event;
import com.team23.eventticketing.event.model.EventStatus;
import com.team23.eventticketing.event.messaging.publishers.EventEventPublisher;
import com.team23.eventticketing.event.repository.EventRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EventServiceStatusTest {

    @Mock
    private EventRepository eventRepository;

    @Mock
    private BookingServiceClient bookingServiceClient;

    @Mock
    private EventEventPublisher eventEventPublisher;

    @Mock
    private CacheUtils cacheUtils;

    @InjectMocks
    private EventService eventService;

    @Test
    void updateEventStatus_ShouldCancelAndPublish_WhenNoActiveBookings() {
        // --- 1. SETUP ---
        Long eventId = 1L;
        Event mockEvent = new Event();
        mockEvent.setId(eventId);
        mockEvent.setStatus(EventStatus.UPCOMING);

        when(eventRepository.findById(eventId)).thenReturn(Optional.of(mockEvent));

        // Mock the Feign client to return 0 active bookings
        when(bookingServiceClient.getEventActiveBookingCount(eventId)).thenReturn(0);

        // --- 2. ACTION ---
        eventService.updateEventStatus(eventId, "CANCELLED");

        // --- 3. VERIFY ---
        // Verify the database was updated
        verify(eventRepository, times(1)).updateStatusOnly(eventId, "CANCELLED");

        // Verify the Cache was cleared
        verify(cacheUtils, times(1)).evict("event-service::event::" + eventId);

        // Verify RabbitMQ Publisher was called with the correct data
        ArgumentCaptor<EventStatusChangedEvent> eventCaptor = ArgumentCaptor.forClass(EventStatusChangedEvent.class);
        verify(eventEventPublisher, times(1)).publishStatusChanged(eventCaptor.capture());

        EventStatusChangedEvent publishedMessage = eventCaptor.getValue();
        assertEquals(eventId, publishedMessage.eventId());
        assertEquals("UPCOMING", publishedMessage.oldStatus());
        assertEquals("CANCELLED", publishedMessage.newStatus());
    }

    @Test
    void updateEventStatus_ShouldThrow400_WhenActiveBookingsExist() {
        // --- 1. SETUP ---
        Long eventId = 1L;
        Event mockEvent = new Event();
        mockEvent.setId(eventId);
        mockEvent.setStatus(EventStatus.UPCOMING);

        when(eventRepository.findById(eventId)).thenReturn(Optional.of(mockEvent));

        // Mock the Feign client to return 1 active booking
        when(bookingServiceClient.getEventActiveBookingCount(eventId)).thenReturn(1);

        // --- 2. ACTION & 3. VERIFY ---
        // Expect a 400 Bad Request exception to be thrown
        ResponseStatusException exception = assertThrows(ResponseStatusException.class, () -> {
            eventService.updateEventStatus(eventId, "CANCELLED");
        });

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        assertEquals("Cannot cancel event with active bookings.", exception.getReason());

        // Verify that the database update and RabbitMQ publish were NEVER called
        verify(eventRepository, never()).updateStatusOnly(any(), any());
        verify(eventEventPublisher, never()).publishStatusChanged(any());
    }
}