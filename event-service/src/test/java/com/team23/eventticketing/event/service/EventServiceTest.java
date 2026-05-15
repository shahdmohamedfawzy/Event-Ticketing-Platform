package com.team23.eventticketing.event.service;

import com.team23.eventticketing.contracts.dto.EventBookingRevenueDTO;
import com.team23.eventticketing.contracts.feign.BookingServiceClient;
import com.team23.eventticketing.event.dto.EventRevenueDTO;
import com.team23.eventticketing.event.model.Event;
import com.team23.eventticketing.event.repository.EventRepository;
import com.team23.eventticketing.event.config.CacheUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class) // Enables Mockito
class EventServiceTest {

    @Mock
    private EventRepository eventRepository;

    @Mock
    private BookingServiceClient bookingServiceClient;

    @Mock
    private CacheUtils cacheUtils;

    @InjectMocks
    private EventService eventService; // Automatically injects the mocks above into the constructor

    @Test
    void getEventRevenue_ShouldMergeLocalEventWithRemoteFeignData() {
        // --- 1. SETUP (The Mocks) ---
        Long eventId = 1L;
        LocalDate startDate = LocalDate.of(2026, 3, 1);
        LocalDate endDate = LocalDate.of(2026, 3, 31);

        // Fake local Event
        Event mockEvent = new Event();
        mockEvent.setId(eventId);
        mockEvent.setName("Cairo Jazz Festival");

        // Fake Feign Client Response
        EventBookingRevenueDTO mockFeignResponse = new EventBookingRevenueDTO();
        mockFeignResponse.setTotalBookings(5L);
        mockFeignResponse.setTotalRevenue(new BigDecimal("3500.00"));
        mockFeignResponse.setAverageBookingAmount(new BigDecimal("700.00"));

        // Tell the mocks what to do when they are called
        when(cacheUtils.get(anyString())).thenReturn(null); // Bypass cache
        when(eventRepository.findById(eventId)).thenReturn(Optional.of(mockEvent));
        when(bookingServiceClient.getEventRevenue(eventId, startDate.toString(), endDate.toString()))
                .thenReturn(mockFeignResponse);

        // --- 2. ACTION ---
        EventRevenueDTO result = eventService.getEventRevenue(eventId, startDate, endDate);

        // --- 3. VERIFY ---
        assertEquals(eventId, result.getEventId());
        assertEquals("Cairo Jazz Festival", result.getName());
        assertEquals(5, result.getTotalBookings());
        assertEquals(3500.0, result.getTotalRevenue());
        assertEquals(700.0, result.getAverageBookingAmount());
    }
}