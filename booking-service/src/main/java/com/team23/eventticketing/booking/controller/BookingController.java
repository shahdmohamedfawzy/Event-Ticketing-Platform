package com.team23.eventticketing.booking.controller;

import com.team23.eventticketing.booking.dto.BookingCostEstimateDTO;
import com.team23.eventticketing.booking.dto.EventRecommendationDTO;
import com.team23.eventticketing.booking.model.Booking;
import com.team23.eventticketing.booking.security.JwtService;
import com.team23.eventticketing.booking.service.BookingService;
import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.MDC;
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
import com.team23.eventticketing.contracts.dto.BookingDTO;
import com.team23.eventticketing.contracts.dto.EventBookingRevenueDTO;
import com.team23.eventticketing.contracts.dto.BookingSummaryDTO;
import java.math.BigDecimal;
@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    private final BookingService bookingService;
    private final JwtService jwtService;

    public BookingController(BookingService bookingService, JwtService jwtService) {
        this.bookingService = bookingService;
        this.jwtService = jwtService;
    }

    @PostMapping
    public ResponseEntity<Booking> createBooking(@RequestBody Booking booking) {
        Booking created = bookingService.createBooking(booking);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/{id}")
    public ResponseEntity<BookingDTO> getBookingById(@PathVariable Long id) {
        BookingDTO booking = bookingService.getBookingDtoById(id);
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

        if (startDate.isAfter(endDate)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "startDate must not be after endDate");
        }

        List<Booking> bookings = bookingService.searchByStatusAndDateRange(
                status, startDate.atStartOfDay(), endDate.atTime(23, 59, 59));

        return ResponseEntity.ok(bookings);

    }

    @PostMapping("/estimate")
    public ResponseEntity<BookingCostEstimateDTO> getBookingCostEstimate(@RequestBody Map<String, Object> request) {
        if (request == null || !(request.get("eventId") instanceof Number eventIdNum)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "eventId is required and must be a number");
        }
        if (!(request.get("ticketCount") instanceof Number ticketCountNum)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "ticketCount is required and must be a number");
        }
        Long eventId = eventIdNum.longValue();
        Integer ticketCount = ticketCountNum.intValue();
        Object tierObj = request.get("ticketTier");
        String ticketTier = (tierObj instanceof String s && !s.isBlank()) ? s : "standard";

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
        if (startDate.isAfter(endDate)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "startDate must not be after endDate");
        }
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
        if (items == null || items.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "items must not be empty");
        }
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

    @GetMapping("/recommendations")
    public ResponseEntity<List<EventRecommendationDTO>> getRecommendations(
            @RequestParam Long userId,
            @RequestParam(defaultValue = "5") Integer limit,
            HttpServletRequest request) {

        JwtCaller caller = getJwtCaller(request);
        if (!"ADMIN".equals(caller.role()) && !caller.userId().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Caller is neither the target user nor an ADMIN");
        }

        return ResponseEntity.ok(bookingService.getRecommendations(userId, limit == null ? 5 : limit));
    }

    private JwtCaller getJwtCaller(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "Missing or malformed Authorization header");
        }
        String token = header.substring(7);
        Claims claims = jwtService.extractAllClaims(token);
        Object uidClaim = claims.get("uid");
        Long uid = uidClaim instanceof Number number ? number.longValue() : Long.valueOf(uidClaim.toString());
        String role = String.valueOf(claims.get("role"));
        return new JwtCaller(uid, role);
    }

    private record JwtCaller(Long userId, String role) {
    }


    @GetMapping("/user/{userId}/summary")
    public BookingSummaryDTO getUserBookingSummary(@PathVariable Long userId) {
        MDC.put("userId", String.valueOf(userId));
        try {
            return bookingService.getUserBookingSummaryInternal(userId);
        } finally {
            MDC.remove("userId");
        }
    }

    @GetMapping("/user/{userId}/active-count")
    public int getActiveBookingCount(@PathVariable Long userId) {
        MDC.put("userId", String.valueOf(userId));
        try {
            return bookingService.getActiveBookingCountForUserInternal(userId);
        } finally {
            MDC.remove("userId");
        }
    }

    @GetMapping("/user/{userId}/count")
    public long getTotalBookingCount(
            @PathVariable Long userId,
            @RequestParam(required = false) String status
    ) {
        MDC.put("userId", String.valueOf(userId));
        try {
            return bookingService.getTotalBookingCountForUserInternal(userId, status);
        } finally {
            MDC.remove("userId");
        }
    }

    @GetMapping("/user/{userId}/total")
    public BigDecimal getUserBookingTotal(
            @PathVariable Long userId,
            @RequestParam String startDate,
            @RequestParam String endDate
    ) {
        MDC.put("userId", String.valueOf(userId));
        try {
            return bookingService.getUserBookingTotalInternal(userId, startDate, endDate);
        } finally {
            MDC.remove("userId");
        }
    }

    @GetMapping("/event/{eventId}/revenue")
    public EventBookingRevenueDTO getEventRevenue(
            @PathVariable Long eventId,
            @RequestParam String startDate,
            @RequestParam String endDate
    ) {
        MDC.put("eventId", String.valueOf(eventId));
        try {
            return bookingService.getEventBookingRevenueInternal(eventId, startDate, endDate);
        } finally {
            MDC.remove("eventId");
        }
    }

    @GetMapping("/event/{eventId}/active-count")
    public int getEventActiveBookingCount(@PathVariable Long eventId) {
        MDC.put("eventId", String.valueOf(eventId));
        try {
            return bookingService.getActiveBookingCountForEventInternal(eventId);
        } finally {
            MDC.remove("eventId");
        }
    }
}
