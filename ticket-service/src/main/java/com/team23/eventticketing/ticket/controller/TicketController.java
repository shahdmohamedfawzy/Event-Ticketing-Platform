package com.team23.eventticketing.ticket.controller;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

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

import com.team23.eventticketing.contracts.dto.EventTicketSummaryDTO;
import com.team23.eventticketing.ticket.dto.BatchTicketRequest;
import com.team23.eventticketing.ticket.dto.CreateTicketRequest;
import com.team23.eventticketing.ticket.dto.EventAttendanceSummaryDTO;
import com.team23.eventticketing.ticket.dto.ScanTicketRequest;
import com.team23.eventticketing.ticket.model.TicketScanEvent;
import com.team23.eventticketing.ticket.dto.NearbyTicketDTO;
import com.team23.eventticketing.ticket.dto.TicketAnalyticsDTO;
import com.team23.eventticketing.ticket.dto.UnusedTicketDTO;
import com.team23.eventticketing.ticket.model.Ticket;
import com.team23.eventticketing.ticket.observer.MongoEventLogger;
import com.team23.eventticketing.ticket.service.TicketService;

@RestController
@RequestMapping("/api/tickets")
public class TicketController {

    private final TicketService ticketService;
    private final MongoEventLogger mongoEventLogger;

    public TicketController(TicketService ticketService, MongoEventLogger mongoEventLogger) {
        this.ticketService = ticketService;
        this.mongoEventLogger = mongoEventLogger;
    }

    @PostMapping
    public ResponseEntity<Ticket> createTicket(@RequestBody Ticket ticket) {
        Ticket created = ticketService.createTicket(ticket);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Ticket> getTicketById(@PathVariable Long id) {
        Ticket ticket = ticketService.getTicketById(id);
        return ResponseEntity.ok(ticket);
    }

    @GetMapping
    public ResponseEntity<List<Ticket>> getAllTickets() {
        List<Ticket> tickets = ticketService.getAllTickets();
        return ResponseEntity.ok(tickets);
    }

    @PutMapping("/{id}")
    public ResponseEntity<Ticket> updateTicket(@PathVariable Long id, @RequestBody Ticket ticket) {
        Ticket updated = ticketService.updateTicket(id, ticket);
        return ResponseEntity.ok(updated);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteTicket(@PathVariable Long id) {
        ticketService.deleteTicket(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/booking/{bookingId}")
    public ResponseEntity<Ticket> issueTicket(@PathVariable Long bookingId, @RequestBody CreateTicketRequest request) {
        Ticket ticket = new Ticket();
        ticket.setAttendeeName(request.getAttendeeName());
        ticket.setTicketCode(request.getTicketCode());
        ticket.setMetadata(request.getMetadata());

        Ticket issued = ticketService.issueTicket(bookingId, ticket);
        return ResponseEntity.status(HttpStatus.CREATED).body(issued);
    }

    @GetMapping("/history")
    public ResponseEntity<List<Ticket>> getTicketsInDateRange(
            @RequestParam String startDate,
            @RequestParam String endDate,
            @RequestParam(required = false) String status) {
        LocalDateTime start, end;
        try {
            // Try parsing with ISO_LOCAL_DATE_TIME first (e.g., 2026-01-01T10:00:00)
            start = LocalDateTime.parse(startDate, DateTimeFormatter.ISO_LOCAL_DATE_TIME);
            end = LocalDateTime.parse(endDate, DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        } catch (Exception e1) {
            try {
                // Fall back to ISO_DATE_TIME (with timezone)
                start = LocalDateTime.parse(startDate, DateTimeFormatter.ISO_DATE_TIME);
                end = LocalDateTime.parse(endDate, DateTimeFormatter.ISO_DATE_TIME);
            } catch (Exception e2) {
                try {
                    // Try date-only format (e.g., 2026-01-01)
                    LocalDate startDate2 = LocalDate.parse(startDate);
                    LocalDate endDate2 = LocalDate.parse(endDate);
                    start = startDate2.atStartOfDay();
                    end = endDate2.atTime(23, 59, 59);
                } catch (Exception e3) {
                    // Final fallback to default parser
                    start = LocalDateTime.parse(startDate);
                    end = LocalDateTime.parse(endDate);
                }
            }
        }
        List<Ticket> tickets = ticketService.getTicketsInDateRange(start, end, status);
        return ResponseEntity.ok(tickets);
    }

    @GetMapping("/booking/{bookingId}/latest")
    public ResponseEntity<Ticket> getLatestTicketForBooking(@PathVariable Long bookingId) {
        Ticket ticket = ticketService.getLatestTicketForBooking(bookingId);
        return ResponseEntity.ok(ticket);
    }

    @GetMapping("/booking/{bookingId}/used-count")
    public ResponseEntity<Map<String, Integer>> getUsedTicketCount(@PathVariable Long bookingId) {
        return ResponseEntity.ok(Map.of("usedCount", ticketService.getUsedTicketCount(bookingId)));
    }

    @GetMapping("/nearby")
    public ResponseEntity<List<NearbyTicketDTO>> findNearbyTickets(
            @RequestParam Double lat,
            @RequestParam Double lon,
            @RequestParam Double radiusKm) {
        List<NearbyTicketDTO> result = ticketService.findNearbyTickets(lat, lon, radiusKm);
        return ResponseEntity.ok(result);
    }

    @PostMapping("/batch")
    public ResponseEntity<java.util.Map<String, Integer>> batchIssueTickets(@RequestBody BatchTicketRequest request) {
        int count = ticketService.batchIssueTickets(request.getBookingId(), request.getTickets());
        return ResponseEntity.status(HttpStatus.CREATED).body(java.util.Map.of("count", count));
    }

    @DeleteMapping("/purge")
    public ResponseEntity<Map<String, Long>> purgeExpiredTickets(@RequestParam int olderThanDays) {
        long deletedCount = ticketService.purgeExpiredTickets(olderThanDays);
        return ResponseEntity.ok(Map.of("deletedCount", deletedCount));
    }

    // S4-F9: Find Unused Tickets for Upcoming Events
    @GetMapping("/unused-upcoming")
    public ResponseEntity<List<UnusedTicketDTO>> findUnusedTicketsForUpcomingEvents() {
        List<UnusedTicketDTO> tickets = ticketService.findUnusedTicketsForUpcomingEvents();
        return ResponseEntity.ok(tickets);
    }

    // S4-F8: Event Attendance Summary
    @GetMapping("/event/{eventId}/attendance-summary")
    public ResponseEntity<EventAttendanceSummaryDTO> getEventAttendanceSummary(@PathVariable Long eventId) {
        EventAttendanceSummaryDTO summary = ticketService.getEventAttendanceSummary(eventId);
        return ResponseEntity.ok(summary);
    }

    @GetMapping("/event/{eventId}/summary")
    public ResponseEntity<EventTicketSummaryDTO> getEventTicketSummary(@PathVariable Long eventId) {
        EventTicketSummaryDTO summary = ticketService.getEventTicketSummary(eventId);
        return ResponseEntity.ok(summary);
    }

    // S4-F10: Ticket Analytics Dashboard
    @GetMapping("/analytics")
    public ResponseEntity<TicketAnalyticsDTO> getAnalytics(
            @RequestParam LocalDate startDate,
            @RequestParam LocalDate endDate) {
        if (startDate.isAfter(endDate)) {
            return ResponseEntity.badRequest().build();
        }
        TicketAnalyticsDTO result = ticketService.getAnalytics(startDate, endDate);
        mongoEventLogger.onEvent("ANALYTICS_VIEWED", result);
        return ResponseEntity.ok(result);
    }

    // S4-F11: Record Ticket Scan Event
    @PostMapping("/{id}/scan")
    public ResponseEntity<TicketScanEvent> recordTicketScanEvent(
            @PathVariable Long id,
            @RequestBody ScanTicketRequest request) {
        TicketScanEvent scanEvent = ticketService.recordTicketScanEvent(id, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(scanEvent);
    }

    // S4-F5: Filter Tickets by Metadata
    @GetMapping("/metadata/search")
    public ResponseEntity<List<Ticket>> filterTicketsByMetadata(
            @RequestParam String key,
            @RequestParam String operator,
            @RequestParam String value) {
        List<Ticket> tickets = ticketService.filterTicketsByMetadata(key, operator, value);
        return ResponseEntity.ok(tickets);
    }
}
