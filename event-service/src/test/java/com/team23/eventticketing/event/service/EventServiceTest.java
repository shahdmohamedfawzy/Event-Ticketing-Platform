package com.team23.eventticketing.event.service;

import com.team23.eventticketing.contracts.dto.EventBookingRevenueDTO;
import com.team23.eventticketing.contracts.events.EventRatedEvent;
import com.team23.eventticketing.contracts.events.EventStatusChangedEvent;
import com.team23.eventticketing.contracts.feign.BookingServiceClient;
import com.team23.eventticketing.event.config.CacheUtils;
import com.team23.eventticketing.event.dto.EventRevenueDTO;
import com.team23.eventticketing.event.dto.RateEventRequest;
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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EventServiceTest {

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

    // =========================================================================
    // [S2-F3] Get Event Booking Revenue Summary Tests
    // =========================================================================

    @Test
    void getEventRevenue_ShouldMergeLocalEventWithRemoteFeignData() {
        // --- SETUP ---
        Long eventId = 1L;
        LocalDate startDate = LocalDate.of(2026, 3, 1);
        LocalDate endDate = LocalDate.of(2026, 3, 31);

        Event mockEvent = new Event();
        mockEvent.setId(eventId);
        mockEvent.setName("Cairo Jazz Festival");

        EventBookingRevenueDTO mockFeignResponse = new EventBookingRevenueDTO();
        mockFeignResponse.setTotalBookings(5L);
        mockFeignResponse.setTotalRevenue(new BigDecimal("3500.00"));
        mockFeignResponse.setAverageBookingAmount(new BigDecimal("700.00"));

        when(cacheUtils.get(anyString())).thenReturn(null);
        when(eventRepository.findById(eventId)).thenReturn(Optional.of(mockEvent));
        when(bookingServiceClient.getEventRevenue(eventId, startDate.toString(), endDate.toString()))
                .thenReturn(mockFeignResponse);

        // --- ACTION ---
        EventRevenueDTO result = eventService.getEventRevenue(eventId, startDate, endDate);

        // --- VERIFY ---
        assertEquals(eventId, result.getEventId());
        assertEquals("Cairo Jazz Festival", result.getName());
        assertEquals(5, result.getTotalBookings());
        assertEquals(3500.0, result.getTotalRevenue());
        assertEquals(700.0, result.getAverageBookingAmount());
    }

    // =========================================================================
    // [S2-F4] Update Event Status Tests
    // =========================================================================

    @Test
    void updateEventStatus_ShouldCancelAndPublish_WhenNoActiveBookings() {
        // --- SETUP ---
        Long eventId = 1L;
        Event mockEvent = new Event();
        mockEvent.setId(eventId);
        mockEvent.setStatus(EventStatus.UPCOMING);

        when(eventRepository.findById(eventId)).thenReturn(Optional.of(mockEvent));
        when(bookingServiceClient.getEventActiveBookingCount(eventId)).thenReturn(0);

        // --- ACTION ---
        eventService.updateEventStatus(eventId, "CANCELLED");

        // --- VERIFY ---
        verify(eventRepository, times(1)).updateStatusOnly(eventId, "CANCELLED");
        verify(cacheUtils, times(1)).evict("event-service::event::" + eventId);

        ArgumentCaptor<EventStatusChangedEvent> eventCaptor = ArgumentCaptor.forClass(EventStatusChangedEvent.class);
        verify(eventEventPublisher, times(1)).publishStatusChanged(eventCaptor.capture());

        EventStatusChangedEvent publishedMessage = eventCaptor.getValue();
        assertEquals(eventId, publishedMessage.eventId());
        assertEquals("UPCOMING", publishedMessage.oldStatus());
        assertEquals("CANCELLED", publishedMessage.newStatus());
    }

    @Test
    void updateEventStatus_ShouldThrow400_WhenActiveBookingsExist() {
        // --- SETUP ---
        Long eventId = 1L;
        Event mockEvent = new Event();
        mockEvent.setId(eventId);
        mockEvent.setStatus(EventStatus.UPCOMING);

        when(eventRepository.findById(eventId)).thenReturn(Optional.of(mockEvent));
        when(bookingServiceClient.getEventActiveBookingCount(eventId)).thenReturn(1);

        // --- ACTION & VERIFY ---
        ResponseStatusException exception = assertThrows(ResponseStatusException.class, () -> {
            eventService.updateEventStatus(eventId, "CANCELLED");
        });

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        verify(eventRepository, never()).updateStatusOnly(any(), any());
        verify(eventEventPublisher, never()).publishStatusChanged(any());
    }

    // =========================================================================
    // [S2-F7] Rate an Event After Attendance Tests
    // =========================================================================

    @Test
    void rateEvent_ShouldCalculateNewRatingAndPublish_WhenValid() {
        // --- SETUP ---
        Long eventId = 1L;
        Long bookingId = 10L;
        Long userId = 55L;

        Event mockEvent = new Event();
        mockEvent.setId(eventId);
        mockEvent.setRating(0.0);
        mockEvent.setTotalRatings(0);

        RateEventRequest request = new RateEventRequest();
        request.setBookingId(bookingId);
        // Using int or double here depends on your RateEventRequest definition.
        // We will pass an integer 5 assuming Java will autobox or cast it.
        request.setRating(5);

        com.team23.eventticketing.contracts.dto.BookingDTO mockBooking = new com.team23.eventticketing.contracts.dto.BookingDTO();
        mockBooking.setId(bookingId);
        mockBooking.setEventId(eventId);
        mockBooking.setUserId(userId);
        mockBooking.setStatus("COMPLETED");

        when(eventRepository.findById(eventId)).thenReturn(Optional.of(mockEvent));
        when(bookingServiceClient.getBooking(bookingId)).thenReturn(mockBooking);

        // --- ACTION ---
        eventService.rateEvent(eventId, request);

        // --- VERIFY ---
        verify(eventRepository, times(1)).updateRating(eventId, 5.0, 1);

        ArgumentCaptor<EventRatedEvent> eventCaptor = ArgumentCaptor.forClass(EventRatedEvent.class);
        verify(eventEventPublisher, times(1)).publishEventRated(eventCaptor.capture());

        EventRatedEvent publishedMessage = eventCaptor.getValue();
        assertEquals(eventId, publishedMessage.eventId());
        assertEquals(bookingId, publishedMessage.bookingId());
        assertEquals(5.0, publishedMessage.rating());
        assertEquals(userId, publishedMessage.userId());
    }

    @Test
    void rateEvent_ShouldThrow400_WhenRatingIsOutOfRange() {
        // --- SETUP ---
        Long eventId = 1L;
        Event mockEvent = new Event();
        mockEvent.setId(eventId);

        RateEventRequest request = new RateEventRequest();
        request.setBookingId(10L);
        request.setRating(6); // Invalid rating!

        when(eventRepository.findById(eventId)).thenReturn(Optional.of(mockEvent));

        // --- ACTION & VERIFY ---
        ResponseStatusException exception = assertThrows(ResponseStatusException.class, () -> {
            eventService.rateEvent(eventId, request);
        });

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        verify(bookingServiceClient, never()).getBooking(any());
    }

    @Test
    void rateEvent_ShouldThrow400_WhenBookingIsNotCompleted() {
        // --- SETUP ---
        Long eventId = 1L;
        Long bookingId = 10L;

        Event mockEvent = new Event();
        mockEvent.setId(eventId);

        RateEventRequest request = new RateEventRequest();
        request.setBookingId(bookingId);
        request.setRating(4);

        com.team23.eventticketing.contracts.dto.BookingDTO mockBooking = new com.team23.eventticketing.contracts.dto.BookingDTO();
        mockBooking.setEventId(eventId);
        mockBooking.setStatus("PENDING"); // Invalid status!

        when(eventRepository.findById(eventId)).thenReturn(Optional.of(mockEvent));
        when(bookingServiceClient.getBooking(bookingId)).thenReturn(mockBooking);

        // --- ACTION & VERIFY ---
        ResponseStatusException exception = assertThrows(ResponseStatusException.class, () -> {
            eventService.rateEvent(eventId, request);
        });

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        verify(eventRepository, never()).updateRating(anyLong(), anyDouble(), anyInt());
    }
}