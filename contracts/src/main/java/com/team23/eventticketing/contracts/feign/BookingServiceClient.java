package com.team23.eventticketing.contracts.feign;

import com.team23.eventticketing.contracts.dto.BookingDTO;
import com.team23.eventticketing.contracts.dto.BookingSummaryDTO;
import com.team23.eventticketing.contracts.dto.EventBookingRevenueDTO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@FeignClient(name = "booking-service", url = "${feign.booking-service.url}")
public interface BookingServiceClient {

    @GetMapping("/api/bookings/{id}")
    BookingDTO getBooking(@PathVariable("id") Long id);

    @GetMapping("/api/bookings/user/{userId}/summary")
    BookingSummaryDTO getUserBookingSummary(@PathVariable("userId") Long userId);

    @GetMapping("/api/bookings/user/{userId}/active-count")
    int getActiveBookingCount(@PathVariable("userId") Long userId);

    @GetMapping("/api/bookings/user/{userId}/count")
    long getTotalBookingCount(
            @PathVariable("userId") Long userId,
            @RequestParam(name = "status", required = false) String status
    );

    @GetMapping("/api/bookings/user/{userId}/total")
    BigDecimal getUserBookingTotal(
            @PathVariable("userId") Long userId,
            @RequestParam("startDate") String startDate,
            @RequestParam("endDate") String endDate
    );

    @GetMapping("/api/bookings/event/{eventId}/revenue")
    EventBookingRevenueDTO getEventRevenue(
            @PathVariable("eventId") Long eventId,
            @RequestParam("startDate") String startDate,
            @RequestParam("endDate") String endDate
    );

    @GetMapping("/api/bookings/event/{eventId}/active-count")
    int getEventActiveBookingCount(@PathVariable("eventId") Long eventId);

    @GetMapping("/api/bookings/{bookingId}/items")
    List<Map<String, Object>> getBookingItems(@PathVariable("bookingId") Long bookingId);
}