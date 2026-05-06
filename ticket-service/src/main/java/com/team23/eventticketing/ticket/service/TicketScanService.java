package com.team23.eventticketing.ticket.service;

import com.team23.eventticketing.ticket.adapter.CassandraRowAdapter;
import com.team23.eventticketing.ticket.dto.TicketScanDTO;
import com.team23.eventticketing.ticket.model.TicketScanEvent;
import com.team23.eventticketing.ticket.repository.TicketRepository;
import com.team23.eventticketing.ticket.repository.TicketScanRepository;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class TicketScanService {

    private final TicketScanRepository ticketScanRepository;
    private final TicketRepository ticketRepository;
    private final CassandraRowAdapter cassandraRowAdapter;

    public TicketScanService(TicketScanRepository ticketScanRepository,
                             TicketRepository ticketRepository,
                             CassandraRowAdapter cassandraRowAdapter) {
        this.ticketScanRepository = ticketScanRepository;
        this.ticketRepository = ticketRepository;
        this.cassandraRowAdapter = cassandraRowAdapter;
    }

    @Cacheable(value = "ticket-service::S4-F12", key = "#ticketId + ':' + #startTime + ':' + #endTime")
    public List<TicketScanDTO> getScanHistory(Long ticketId, Instant startTime, Instant endTime) {
        ticketRepository.findById(ticketId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticket not found"));

        List<TicketScanEvent> events = ticketScanRepository.findByKeyTicketId(ticketId);

        if (startTime != null && endTime != null) {
            final Instant start = startTime;
            final Instant end = endTime;
            events = events.stream()
                    .filter(e -> !e.getKey().getTimestamp().isBefore(start)
                              && !e.getKey().getTimestamp().isAfter(end))
                    .collect(Collectors.toList());
        }

        return events.stream().map(cassandraRowAdapter::adapt).collect(Collectors.toList());
    }
}