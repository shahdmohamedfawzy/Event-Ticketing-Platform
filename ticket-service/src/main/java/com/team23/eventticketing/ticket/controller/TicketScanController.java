package com.team23.eventticketing.ticket.controller;

import com.team23.eventticketing.ticket.dto.TicketScanDTO;
import com.team23.eventticketing.ticket.service.TicketScanService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.HashMap;

@RestController
@RequestMapping("/api/tickets")
public class TicketScanController {

    private final TicketScanService ticketScanService;

    public TicketScanController(TicketScanService ticketScanService) {
        this.ticketScanService = ticketScanService;
    }

    // S4-F12: Get Ticket Scan History
    @GetMapping("/{id}/scans")
    public ResponseEntity<?> getTicketScanHistory(
            @PathVariable Long id,
            @RequestParam(required = false) String startTime,
            @RequestParam(required = false) String endTime) {

        try {
            Instant start = startTime != null ? parseToInstant(startTime) : null;
            Instant end   = endTime   != null ? parseToInstant(endTime)   : null;
            List<TicketScanDTO> history = ticketScanService.getScanHistory(id, start, end);
            return ResponseEntity.ok(history);
        } catch (ResponseStatusException e) {
            Map<String, String> error = new HashMap<>();
            error.put("error", e.getReason());
            return ResponseEntity.status(e.getStatusCode()).body(error);
        }
    }

    private Instant parseToInstant(String value) {
        try {
            return Instant.parse(value);
        } catch (Exception e1) {
            try {
                return LocalDateTime.parse(value, DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                        .atZone(ZoneId.systemDefault())
                        .toInstant();
            } catch (Exception e2) {
                return LocalDateTime.parse(value)
                        .atZone(ZoneId.systemDefault())
                        .toInstant();
            }
        }
    }
}