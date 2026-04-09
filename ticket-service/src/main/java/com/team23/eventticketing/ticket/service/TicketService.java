package com.team23.eventticketing.ticket.service;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.team23.eventticketing.ticket.dto.CreateTicketRequest;
import com.team23.eventticketing.ticket.model.Ticket;
import com.team23.eventticketing.ticket.model.TicketStatus;
import com.team23.eventticketing.ticket.repository.TicketRepository;

@Service
public class TicketService {

    private final TicketRepository ticketRepository;

    public TicketService(TicketRepository ticketRepository) {
        this.ticketRepository = ticketRepository;
    }

    @Transactional
    public Ticket createTicket(Ticket ticket) {
        return ticketRepository.save(ticket);
    }

    public Ticket getTicketById(Long id) {
        return ticketRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticket not found with id: " + id));
    }

    public List<Ticket> getAllTickets() {
        return ticketRepository.findAll();
    }

    @Transactional
    public Ticket updateTicket(Long id, Ticket ticket) {
        Ticket existing = ticketRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticket not found with id: " + id));

        existing.setBookingId(ticket.getBookingId());
        existing.setAttendeeName(ticket.getAttendeeName());
        existing.setTicketCode(ticket.getTicketCode());
        existing.setStatus(ticket.getStatus());
        existing.setMetadata(ticket.getMetadata());

        return ticketRepository.save(existing);
    }

    @Transactional
    public void deleteTicket(Long id) {
        ticketRepository.deleteById(id);
    }

    @Transactional
    public Ticket issueTicket(Long bookingId, Ticket ticket) {
        // Verify booking exists using native SQL query
        if (ticketRepository.existsBookingById(bookingId) == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found with id: " + bookingId);
        }

        // Set booking ID and initial status
        ticket.setBookingId(bookingId);
        ticket.setStatus(com.team23.eventticketing.ticket.model.TicketStatus.VALID);
        // issuedAt will be set by @PrePersist hook

        return ticketRepository.save(ticket);
    }

    public List<Ticket> getTicketsInDateRange(LocalDateTime startDate, LocalDateTime endDate, String status) {
        if (status == null || status.isEmpty()) {
            return ticketRepository.findByIssuedAtBetweenOrderByIssuedAtAsc(startDate, endDate);
        } else {
            com.team23.eventticketing.ticket.model.TicketStatus ticketStatus = 
                com.team23.eventticketing.ticket.model.TicketStatus.valueOf(status.toUpperCase());
            return ticketRepository.findByIssuedAtBetweenAndStatusOrderByIssuedAtAsc(startDate, endDate, ticketStatus);
        }
    }

    public Ticket getLatestTicketForBooking(Long bookingId) {
        // Verify booking exists using native SQL query
        if (ticketRepository.existsBookingById(bookingId) == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found with id: " + bookingId);
        }

        // Find and return the latest ticket for this booking
        return ticketRepository.findFirstByBookingIdOrderByIssuedAtDesc(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No tickets found for booking: " + bookingId));
    }

    @Transactional
    public int batchIssueTickets(Long bookingId, List<CreateTicketRequest> ticketRequests) {
        if (ticketRepository.existsBookingById(bookingId) == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found with id: " + bookingId);
        }

        List<String> codes = ticketRequests.stream()
                .map(CreateTicketRequest::getTicketCode)
                .collect(Collectors.toList());
        Set<String> uniqueCodes = new HashSet<>(codes);
        if (uniqueCodes.size() != codes.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Duplicate ticket codes found in batch");
        }

        List<Ticket> tickets = ticketRequests.stream().map(req -> {
            Ticket t = new Ticket();
            t.setBookingId(bookingId);
            t.setAttendeeName(req.getAttendeeName());
            t.setTicketCode(req.getTicketCode());
            t.setStatus(TicketStatus.VALID);
            t.setMetadata(req.getMetadata());
            return t;
        }).collect(Collectors.toList());

        ticketRepository.saveAll(tickets);
        return tickets.size();
    }
}
