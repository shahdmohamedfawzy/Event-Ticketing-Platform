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
import com.team23.eventticketing.booking.dto.BookingAnalyticsDTO;
import java.util.List;
import java.util.Map;
import com.team23.eventticketing.booking.dto.BookingItemRequest;
import com.team23.eventticketing.booking.dto.BookingDetailsDTO;
import com.team23.eventticketing.booking.model.BookingItem;
import com.team23.eventticketing.booking.dto.BookingAnalyticsDashboardDTO;
import java.time.LocalDateTime;
import org.springframework.web.server.ResponseStatusException;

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

    @PutMapping("/{id}/complete")
    public ResponseEntity<Booking> completeBooking(@PathVariable Long id) {
        Booking completed = bookingService.completeBooking(id);
        return ResponseEntity.ok(completed);
    }

    @GetMapping("/analytics")
    public ResponseEntity<BookingAnalyticsDTO> getAnalytics(
            @RequestParam LocalDate startDate,
            @RequestParam LocalDate endDate) {
        return ResponseEntity.ok(bookingService.getAnalytics(
                startDate.atStartOfDay(), endDate.atTime(23, 59, 59)));
    }
    @PutMapping("/{id}/cancel")
    public ResponseEntity<Void> cancelBooking(@PathVariable Long id) {
        bookingService.cancelBooking(id);
        return ResponseEntity.ok().build();
    }
    @PostMapping("/{bookingId}/items")
    public ResponseEntity<Booking> addItems(
            @PathVariable Long bookingId,
            @RequestBody List<BookingItemRequest> items) {
        return ResponseEntity.ok(bookingService.addItemsToBooking(bookingId, items));
    }

    @GetMapping("/{bookingId}/items")
    public ResponseEntity<List<BookingItem>> getBookingItems(@PathVariable Long bookingId) {
        return ResponseEntity.ok(bookingService.getBookingItems(bookingId));
    }
    @GetMapping("/metadata/search")
    public ResponseEntity<List<Booking>> filterByMetadata(
            @RequestParam String key,
            @RequestParam String value) {
        List<Booking> bookings = bookingService.filterByMetadata(key, value);
        return ResponseEntity.ok(bookings);
    }

    @GetMapping("/{bookingId}/details")
    public ResponseEntity<BookingDetailsDTO> getBookingDetails(@PathVariable Long bookingId) {
        return ResponseEntity.ok(bookingService.getBookingDetails(bookingId));
    }
    @PostMapping("/{bookingId}/record-attendance")
    public ResponseEntity<Map<String, Object>> recordAttendance(@PathVariable Long bookingId) {
        return ResponseEntity.ok(bookingService.recordAttendance(bookingId));
    }

    @GetMapping("/analytics/dashboard")
    public ResponseEntity<BookingAnalyticsDashboardDTO> getAnalyticsDashboard(
            @RequestParam String startDate,
            @RequestParam String endDate) {

        LocalDate start = LocalDate.parse(startDate);
        LocalDate end   = LocalDate.parse(endDate);

        if (start.isAfter(end)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "startDate must not be after endDate");
        }

        // Log ANALYTICS_VIEWED on every call, even cache hits
        bookingService.logAnalyticsViewed();

        LocalDateTime startDT = start.atStartOfDay();
        LocalDateTime endDT   = end.atTime(23, 59, 59, 999_000_000);

        BookingAnalyticsDashboardDTO dto = bookingService.getAnalyticsDashboard(startDT, endDT);
        return ResponseEntity.ok(dto);
    }
}
