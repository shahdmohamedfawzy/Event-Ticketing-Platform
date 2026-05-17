package com.team23.eventticketing.ticket.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.team23.eventticketing.contracts.dto.EventTicketSummaryDTO;
import com.team23.eventticketing.contracts.feign.BookingServiceClient;
import com.team23.eventticketing.contracts.dto.BookingDTO;
import com.team23.eventticketing.contracts.dto.EventDTO;
import com.team23.eventticketing.contracts.dto.VenueCoordsDTO;
import com.team23.eventticketing.contracts.feign.BookingServiceClient;
import com.team23.eventticketing.contracts.feign.EventServiceClient;
import com.team23.eventticketing.ticket.dto.CreateTicketRequest;
import com.team23.eventticketing.ticket.messaging.config.RabbitMQConfig;
import com.team23.eventticketing.ticket.dto.ScanTicketRequest;
import com.team23.eventticketing.ticket.dto.TicketAnalyticsDTO;
import com.team23.eventticketing.ticket.dto.EventAttendanceSummaryDTO;
import com.team23.eventticketing.ticket.dto.NearbyTicketDTO;
import com.team23.eventticketing.ticket.dto.UnusedTicketDTO;
import com.team23.eventticketing.ticket.model.Ticket;
import com.team23.eventticketing.ticket.model.TicketScanEvent;
import com.team23.eventticketing.ticket.model.TicketScanEventKey;
import com.team23.eventticketing.ticket.model.TicketStatus;
import com.team23.eventticketing.ticket.observer.MongoEventLogger;
import com.team23.eventticketing.ticket.repository.CassandraTicketScanRepository;
import com.team23.eventticketing.ticket.repository.TicketRepository;

import feign.FeignException;

import java.time.Instant;

@Service
public class TicketService {

    private static final Logger log = LoggerFactory.getLogger(TicketService.class);

    private final TicketRepository ticketRepository;
    private final MongoEventLogger mongoEventLogger;
    private final CassandraTicketScanRepository cassandraTicketScanRepository;
    private final BookingServiceClient bookingServiceClient;
    private final RabbitTemplate rabbitTemplate;
    private final EventServiceClient eventServiceClient;

    public TicketService(TicketRepository ticketRepository, MongoEventLogger mongoEventLogger,
                         CassandraTicketScanRepository cassandraTicketScanRepository,
                         BookingServiceClient bookingServiceClient,
                         RabbitTemplate rabbitTemplate,
                         EventServiceClient eventServiceClient) {
        this.ticketRepository = ticketRepository;
        this.mongoEventLogger = mongoEventLogger;
        this.cassandraTicketScanRepository = cassandraTicketScanRepository;
        this.bookingServiceClient = bookingServiceClient;
        this.rabbitTemplate = rabbitTemplate;
        this.eventServiceClient = eventServiceClient;
    }

    @Transactional
    public Ticket createTicket(Ticket ticket) {
        if (ticket.getStatus() == null) {
            ticket.setStatus(TicketStatus.VALID);
        }
        return ticketRepository.save(ticket);
    }

    @Cacheable(value = "ticket-service::ticket", key = "#id")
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

        // Validate unique constraint on ticketCode - only check if code is being changed
        String newCode = ticket.getTicketCode();
        String existingCode = existing.getTicketCode();
        if (newCode != null && !newCode.equals(existingCode)) {
            boolean codeExists = ticketRepository.existsByTicketCode(newCode);
            if (codeExists) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Ticket code already exists: " + newCode);
            }
        }

        if (ticket.getBookingId() != null) {
            existing.setBookingId(ticket.getBookingId());
        }
        if (ticket.getAttendeeName() != null) {
            existing.setAttendeeName(ticket.getAttendeeName());
        }
        if (newCode != null) {
            existing.setTicketCode(newCode);
        }
        if (ticket.getStatus() != null) {
            existing.setStatus(ticket.getStatus());
        }
        if (ticket.getMetadata() != null) {
            existing.setMetadata(ticket.getMetadata());
        }

        try {
            Ticket saved = ticketRepository.save(existing);
            mongoEventLogger.onEvent("TICKET_UPDATED", saved);
            return saved;
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Update failed: " + e.getMessage());
        }
    }

    @Transactional
    public void deleteTicket(Long id) {
        ticketRepository.deleteById(id);
        mongoEventLogger.onEvent("TICKET_DELETED", Map.of("ticketId", id));
    }

    @Caching(evict = {
        @CacheEvict(value = "ticket-service::S4-F1", allEntries = true),
        @CacheEvict(value = "ticket-service::S4-F6", allEntries = true)
    })
    @Transactional
    public Ticket issueTicket(Long bookingId, Ticket ticket) {
        // Verify booking exists using native SQL query
        if (ticketRepository.existsBookingById(bookingId) == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found with id: " + bookingId);
        }

        // Check for duplicate ticket code
        if (ticket.getTicketCode() != null && !ticketRepository.findByTicketCodeIn(List.of(ticket.getTicketCode())).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Duplicate ticket codes found");
        }

        // Set booking ID and initial status
        ticket.setBookingId(bookingId);
        ticket.setStatus(com.team23.eventticketing.ticket.model.TicketStatus.VALID);
        // issuedAt will be set by @PrePersist hook

        Ticket savedTicket = ticketRepository.save(ticket);
        mongoEventLogger.onEvent("TICKET_ISSUED", savedTicket);
        return savedTicket;
    }

    @Cacheable(value = "ticket-service::S4-F6", key = "#startDate + '::' + #endDate + '::' + #status")
    public List<Ticket> getTicketsInDateRange(LocalDateTime startDate, LocalDateTime endDate, String status) {
        if (status == null || status.isEmpty()) {
            return ticketRepository.findByIssuedAtBetweenOrderByIssuedAtAsc(startDate, endDate);
        } else {
            try {
                com.team23.eventticketing.ticket.model.TicketStatus ticketStatus = 
                    com.team23.eventticketing.ticket.model.TicketStatus.valueOf(status.toUpperCase());
                return ticketRepository.findByIssuedAtBetweenAndStatusOrderByIssuedAtAsc(startDate, endDate, ticketStatus);
            } catch (IllegalArgumentException e) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid status value: " + status);
            }
        }
    }

    @Caching(evict = {
        @CacheEvict(value = "ticket-service::S4-F10", allEntries = true),
        @CacheEvict(value = "ticket-service::ticket", allEntries = true)
    })
    @Transactional
    public long purgeExpiredTickets(int olderThanDays) {
        LocalDateTime cutoff = LocalDateTime.now().minusDays(olderThanDays);
        long count = ticketRepository.countExpiredOrCancelledBefore(cutoff);
        ticketRepository.deleteExpiredOrCancelledBefore(cutoff);
        mongoEventLogger.onEvent("OLD_DATA_PURGED", Map.of("olderThanDays", olderThanDays, "purgedCount", count));
        return count;
    }

    @Cacheable(value = "ticket-service::S4-F1", key = "#bookingId")
    public Ticket getLatestTicketForBooking(Long bookingId) {
        // Verify booking exists using native SQL query
        if (ticketRepository.existsBookingById(bookingId) == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found with id: " + bookingId);
        }

        // Find and return the latest ticket for this booking
        return ticketRepository.findFirstByBookingIdOrderByIssuedAtDesc(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No tickets found for booking: " + bookingId));
    }

    public int getUsedTicketCount(Long bookingId) {
        return (int) ticketRepository.countByBookingIdAndStatus(bookingId, TicketStatus.USED);
    }

    @Cacheable(value = "ticket-service::S4-READ-DB::event-summary", key = "#eventId")
    public EventTicketSummaryDTO getEventTicketSummary(Long eventId) {
        EventTicketSummaryDTO summary = new EventTicketSummaryDTO();
        summary.setTotalTicketsSold(ticketRepository.countByEventId(eventId));
        summary.setUsedCount(ticketRepository.countByEventIdAndStatus(eventId, TicketStatus.USED));
        return summary;
    }

    @Cacheable(value = "ticket-service::S4-F3", key = "#lat + '::' + #lon + '::' + #radiusKm")
    public List<NearbyTicketDTO> findNearbyTickets(Double lat, Double lon, Double radiusKm) {
        // Step 1: local query — VALID tickets only, no JOIN to other services
        List<Ticket> validTickets = ticketRepository.findAll().stream()
                .filter(t -> t.getStatus() == TicketStatus.VALID)
                .collect(Collectors.toList());

        // request-scoped cache: eventId → (lat, lon, name)
        Map<Long, double[]> coordsCache = new HashMap<>();
        Map<Long, String> nameCache = new HashMap<>();

        List<NearbyTicketDTO> result = new ArrayList<>();

        for (Ticket ticket : validTickets) {
            try {
                // Step 2: Feign → booking-service to get eventId
                BookingDTO booking = bookingServiceClient.getBooking(ticket.getBookingId());
                Long eventId = booking.getEventId();

                // Step 3: Feign → event-service venue-coords (cached per unique eventId)
                if (!coordsCache.containsKey(eventId)) {
                    VenueCoordsDTO coords = eventServiceClient.getEventVenueCoords(eventId);
                    EventDTO event = eventServiceClient.getEvent(eventId);
                    if (coords.getVenueLat() != null && coords.getVenueLon() != null) {
                        coordsCache.put(eventId, new double[]{coords.getVenueLat(), coords.getVenueLon()});
                        nameCache.put(eventId, event.getName());
                    }
                }

                if (!coordsCache.containsKey(eventId)) continue;

                double[] coords = coordsCache.get(eventId);
                double eLat = coords[0];
                double eLon = coords[1];

                // Step 4: Euclidean distance × 111, filter by radius
                double distance = Math.sqrt(
                        Math.pow(eLat - lat, 2) + Math.pow(eLon - lon, 2)
                ) * 111;

                if (distance <= radiusKm) {
                    result.add(NearbyTicketDTO.builder()
                            .ticketId(ticket.getId())
                            .attendeeName(ticket.getAttendeeName())
                            .bookingId(ticket.getBookingId())
                            .eventName(nameCache.get(eventId))
                            .eventLat(eLat)
                            .eventLon(eLon)
                            .distanceKm(distance)
                            .build());
                }
            } catch (FeignException e) {
                log.warn("Skipping ticket {} due to Feign error: {}", ticket.getId(), e.getMessage());
            }
        }

        // sort ascending by distanceKm
        result.sort(Comparator.comparingDouble(NearbyTicketDTO::getDistanceKm));
        return result;
    }

    @Caching(evict = {
        @CacheEvict(value = "ticket-service::S4-F1", allEntries = true),
        @CacheEvict(value = "ticket-service::S4-F6", allEntries = true)
    })
    @Transactional
    public int batchIssueTickets(Long bookingId, List<CreateTicketRequest> ticketRequests) {
        try {
            bookingServiceClient.getBooking(bookingId);
        } catch (feign.FeignException e) {
            if (e.status() == 404) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found with id: " + bookingId);
            }
            throw e;
        }

        List<String> codes = ticketRequests.stream()
                .map(CreateTicketRequest::getTicketCode)
                .collect(Collectors.toList());
        Set<String> uniqueCodes = new HashSet<>(codes);
        if (uniqueCodes.size() != codes.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Duplicate ticket codes found in batch");
        }
        if (!ticketRepository.findByTicketCodeIn(codes).isEmpty()) {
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

        tickets.forEach(t -> rabbitTemplate.convertAndSend(
                RabbitMQConfig.TICKET_EXCHANGE,
                RabbitMQConfig.TICKET_ISSUED_KEY,
                Map.of("ticketId", t.getId(), "bookingId", bookingId,
                        "attendeeName", t.getAttendeeName(), "ticketCode", t.getTicketCode())
        ));

        mongoEventLogger.onEvent("BATCH_ISSUED", Map.of("bookingId", bookingId, "count", tickets.size()));
        return tickets.size();
    }

    // S4-F9: Find Unused Tickets for Upcoming Events
    @Cacheable(value = "ticket-service::S4-F9", key = "'all'")
    public List<UnusedTicketDTO> findUnusedTicketsForUpcomingEvents() {
        Object[] results = ticketRepository.findUnusedTicketsForUpcomingEvents();
        List<UnusedTicketDTO> tickets = new ArrayList<>();

        if (results != null && results.length > 0) {
            for (Object result : results) {
                Object[] row = (Object[]) result;
                UnusedTicketDTO dto = UnusedTicketDTO.builder()
                        .ticketId(((Number) row[0]).longValue())
                        .attendeeName((String) row[1])
                        .ticketCode((String) row[2])
                        .bookingId(((Number) row[3]).longValue())
                        .eventName((String) row[4])
                        .eventDate((LocalDateTime) row[5])
                        .build();
                tickets.add(dto);
            }
        }

        return tickets;
    }

    // S4-F8: Event Attendance Summary
    @Cacheable(value = "ticket-service::S4-F8", key = "#eventId")
    public EventAttendanceSummaryDTO getEventAttendanceSummary(Long eventId) {
        List<Object[]> results = ticketRepository.getEventAttendanceSummary(eventId);

        if (results == null || results.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No tickets found for event: " + eventId);
        }

        Object[] result = results.get(0);
        Integer total = ((Number) result[0]).intValue();
        Integer used = result[1] != null ? ((Number) result[1]).intValue() : 0;
        Integer valid = result[2] != null ? ((Number) result[2]).intValue() : 0;
        LocalDateTime lastCheckIn = (LocalDateTime) result[3];
        double rate = (total > 0) ? (used * 100.0 / total) : 0.0;

        return EventAttendanceSummaryDTO.builder()
                .eventId(eventId)
                .totalTickets(total)
                .usedTickets(used)
                .validTickets(valid)
                .attendanceRate(rate)
                .lastCheckIn(lastCheckIn)
                .build();
    }

    @Cacheable(value = "ticket-service::S4-F10", key = "#startDate + '::' + #endDate")
    public TicketAnalyticsDTO getAnalytics(LocalDate startDate, LocalDate endDate) {
        LocalDateTime start = startDate.atStartOfDay();
        LocalDateTime end = endDate.atTime(23, 59, 59, 999_000_000);

        List<Object[]> rows = ticketRepository.countByStatusInRange(start, end);

        Map<String, Long> byStatus = new HashMap<>();
        for (Object[] row : rows) {
            byStatus.put((String) row[0], ((Number) row[1]).longValue());
        }

        long totalIssued = byStatus.values().stream().mapToLong(Long::longValue).sum();
        long usedCount = byStatus.getOrDefault("USED", 0L);
        long validCount = byStatus.getOrDefault("VALID", 0L);
        long expiredCount = byStatus.getOrDefault("EXPIRED", 0L);
        long cancelledCount = byStatus.getOrDefault("CANCELLED", 0L);
        double attendanceRate = totalIssued == 0 ? 0.0 : (double) usedCount / totalIssued;

        return TicketAnalyticsDTO.builder()
                .totalIssued(totalIssued)
                .usedCount(usedCount)
                .validCount(validCount)
                .expiredCount(expiredCount)
                .cancelledCount(cancelledCount)
                .attendanceRate(attendanceRate)
                .ticketsByStatus(byStatus)
                .build();
    }

    // S4-F11: Record Ticket Scan Event
    @Caching(evict = {
        @CacheEvict(value = "ticket-service::S4-F10", allEntries = true),
        @CacheEvict(value = "ticket-service::S4-F12", allEntries = true)
    })
    public TicketScanEvent recordTicketScanEvent(Long ticketId, ScanTicketRequest request) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticket not found with id: " + ticketId));

        TicketScanEventKey key = new TicketScanEventKey(ticketId, Instant.now());
        TicketScanEvent scanEvent = new TicketScanEvent(
                key,
                request.getScanType(),
                ticket.getAttendeeName(),
                request.getGate(),
                request.getSection(),
                request.getSeatNumber(),
                request.getNotes()
        );

        try {
            cassandraTicketScanRepository.save(scanEvent);
            // Brief pause to ensure Cassandra write is visible to subsequent reads
            // on the same session (single-node eventual-consistency window)
            Thread.sleep(100);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.warn("Failed to persist scan event to Cassandra: {}", e.getMessage());
        }

        mongoEventLogger.onEvent("TRACKING_RECORDED", Map.of(
                "ticketId", ticketId,
                "scanType", request.getScanType() != null ? request.getScanType() : ""
        ));

        return scanEvent;
    }

    // S4-F5: Filter Tickets by Metadata
    @Cacheable(value = "ticket-service::S4-F5", key = "#key + '::' + #operator + '::' + #value")
    public List<Ticket> filterTicketsByMetadata(String key, String operator, String value) {
        if (!operator.equals("eq") && !operator.equals("gt") && !operator.equals("lt")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid operator. Allowed: eq, gt, lt");
        }

        return switch (operator) {
            case "eq" -> ticketRepository.findByMetadataKeyEqualsValue(key, value);
            case "gt" -> ticketRepository.findByMetadataKeyGreaterThan(key, value);
            case "lt" -> ticketRepository.findByMetadataKeyLessThan(key, value);
            default -> List.of();
        };
    }
}
