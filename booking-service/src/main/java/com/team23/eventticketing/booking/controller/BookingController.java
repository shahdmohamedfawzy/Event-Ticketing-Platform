package com.team23.eventticketing.booking.controller;

import com.team23.eventticketing.booking.dto.BookingCostEstimateDTO;
import com.team23.eventticketing.booking.model.Booking;
import com.team23.eventticketing.booking.service.BookingService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    private final BookingService bookingService;

    public BookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @PostMapping
    public ResponseEntity<Booking> createBooking(@RequestBody Booking booking) {
        Booking created = bookingService.createBooking(booking);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Booking> getBookingById(@PathVariable Long id) {
        Booking booking = bookingService.getBookingById(id);
        return ResponseEntity.ok(booking);
    }

    @GetMapping
    public ResponseEntity<List<Booking>> getAllBookings() {
        List<Booking> bookings = bookingService.getAllBookings();
        return ResponseEntity.ok(bookings);
    }

    @PutMapping("/{id}")
    public ResponseEntity<Booking> updateBooking(@PathVariable Long id, @RequestBody Booking booking) {
        Booking updated = bookingService.updateBooking(id, booking);
        return ResponseEntity.ok(updated);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteBooking(@PathVariable Long id) {
        bookingService.deleteBooking(id);
        return ResponseEntity.noContent().build();
    }

    

    @GetMapping("/search")
    public ResponseEntity<List<Booking>> searchBookings(
        @RequestParam(required = false) String status,
        @RequestParam LocalDate startDate,
        @RequestParam LocalDate endDate) {

        List<Booking> bookings = bookingService.searchByStatusAndDateRange(
                status, startDate.atStartOfDay(), endDate.atTime(23, 59, 59));

        return ResponseEntity.ok(bookings);

    }

    @PostMapping("/estimate")
    public ResponseEntity<BookingCostEstimateDTO> getBookingCostEstimate(@RequestBody Map<String, Object> request) {
        Long eventId = ((Number) request.get("eventId")).longValue();
        Integer ticketCount = ((Number) request.get("ticketCount")).intValue();
        String ticketTier = (String) request.get("ticketTier");

        BookingCostEstimateDTO estimate = bookingService.getBookingCostEstimate(eventId, ticketCount, ticketTier);
        return ResponseEntity.ok(estimate);
    }

    @PutMapping("/{bookingId}/confirm")
    public ResponseEntity<Booking> confirmBooking(
        @PathVariable Long bookingId,
        @RequestParam Long eventId) {

        Booking confirmed = bookingService.confirmBooking(bookingId, eventId);
        return ResponseEntity.ok(confirmed);
    }
}
