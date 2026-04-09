package com.team23.eventticketing.ticket.controller;

import java.time.LocalDateTime;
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

import com.team23.eventticketing.ticket.dto.BatchTicketRequest;
import com.team23.eventticketing.ticket.dto.CreateTicketRequest;
import com.team23.eventticketing.ticket.dto.NearbyTicketDTO;
import com.team23.eventticketing.ticket.dto.UnusedTicketDTO;
import com.team23.eventticketing.ticket.dto.EventAttendanceSummaryDTO;
import com.team23.eventticketing.ticket.model.Ticket;
import com.team23.eventticketing.ticket.service.TicketService;

@RestController
@RequestMapping("/api/tickets")
public class TicketController {

    private final TicketService ticketService;

    public TicketController(TicketService ticketService) {
        this.ticketService = ticketService;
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
            @RequestParam LocalDateTime startDate,
            @RequestParam LocalDateTime endDate,
            @RequestParam(required = false) String status) {
        List<Ticket> tickets = ticketService.getTicketsInDateRange(startDate, endDate, status);
        return ResponseEntity.ok(tickets);
    }

    @GetMapping("/booking/{bookingId}/latest")
    public ResponseEntity<Ticket> getLatestTicketForBooking(@PathVariable Long bookingId) {
        Ticket ticket = ticketService.getLatestTicketForBooking(bookingId);
        return ResponseEntity.ok(ticket);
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
    @GetMapping("/event/{eventId}/summary")
    public ResponseEntity<EventAttendanceSummaryDTO> getEventAttendanceSummary(@PathVariable Long eventId) {
        EventAttendanceSummaryDTO summary = ticketService.getEventAttendanceSummary(eventId);
        return ResponseEntity.ok(summary);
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
