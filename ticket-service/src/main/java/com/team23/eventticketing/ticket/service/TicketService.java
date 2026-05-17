package com.team23.eventticketing.ticket.service;

import java.time.Instant;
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

import com.team23.eventticketing.contracts.dto.BookingDTO;
import com.team23.eventticketing.contracts.dto.EventDTO;
import com.team23.eventticketing.contracts.dto.EventTicketSummaryDTO;
import com.team23.eventticketing.contracts.dto.VenueCoordsDTO;
import com.team23.eventticketing.contracts.events.TicketCancelledEvent;
import com.team23.eventticketing.contracts.events.TicketIssuedEvent;
import com.team23.eventticketing.contracts.events.TicketStatusChangedEvent;
import com.team23.eventticketing.contracts.feign.BookingServiceClient;
import com.team23.eventticketing.contracts.feign.EventServiceClient;
import com.team23.eventticketing.ticket.dto.CreateTicketRequest;
import com.team23.eventticketing.ticket.dto.EventAttendanceSummaryDTO;
import com.team23.eventticketing.ticket.dto.NearbyTicketDTO;
import com.team23.eventticketing.ticket.dto.ScanTicketRequest;
import com.team23.eventticketing.ticket.dto.TicketAnalyticsDTO;
import com.team23.eventticketing.ticket.dto.UnusedTicketDTO;
import com.team23.eventticketing.ticket.messaging.config.RabbitMQConfig;
import com.team23.eventticketing.ticket.model.Ticket;
import com.team23.eventticketing.ticket.model.TicketScanEvent;
import com.team23.eventticketing.ticket.model.TicketScanEventKey;
import com.team23.eventticketing.ticket.model.TicketStatus;
import com.team23.eventticketing.ticket.observer.MongoEventLogger;
import com.team23.eventticketing.ticket.repository.CassandraTicketScanRepository;
import com.team23.eventticketing.ticket.repository.TicketRepository;

import feign.FeignException;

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
        TicketStatus previousStatus = existing.getStatus();
        if (ticket.getStatus() != null) {
            existing.setStatus(ticket.getStatus());
        }
        if (ticket.getMetadata() != null) {
            existing.setMetadata(ticket.getMetadata());
        }

        try {
            Ticket saved = ticketRepository.save(existing);
            mongoEventLogger.onEvent("TICKET_UPDATED", saved);
            if (ticket.getStatus() != null && ticket.getStatus() != previousStatus) {
                publishTicketStatusChanged(saved, saved.getStatus().name());
            }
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

    // S4-F2: issue ticket — Feign-validate booking, populate eventId, publish ticket.issued.
    @Caching(evict = {
        @CacheEvict(value = "ticket-service::S4-F1", allEntries = true),
        @CacheEvict(value = "ticket-service::S4-F6", allEntries = true),
        @CacheEvict(value = "ticket-service::S4-F8", allEntries = true),
        @CacheEvict(value = "ticket-service::S4-READ-DB::event-summary", allEntries = true)
    })
    @Transactional
    public Ticket issueTicket(Long bookingId, Ticket ticket) {
        BookingDTO booking = fetchBookingOr404(bookingId);

        if (ticket.getTicketCode() != null
                && !ticketRepository.findByTicketCodeIn(List.of(ticket.getTicketCode())).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Duplicate ticket codes found");
        }

        ticket.setBookingId(bookingId);
        ticket.setEventId(booking.getEventId());
        ticket.setStatus(TicketStatus.VALID);

        Ticket savedTicket = ticketRepository.save(ticket);
        mongoEventLogger.onEvent("TICKET_ISSUED", savedTicket);
        publishTicketIssued(savedTicket);
        return savedTicket;
    }

    @Cacheable(value = "ticket-service::S4-F6", key = "#startDate + '::' + #endDate + '::' + #status")
    public List<Ticket> getTicketsInDateRange(LocalDateTime startDate, LocalDateTime endDate, String status) {
        if (status == null || status.isEmpty()) {
            return ticketRepository.findByIssuedAtBetweenOrderByIssuedAtAsc(startDate, endDate);
        } else {
            try {
                TicketStatus ticketStatus = TicketStatus.valueOf(status.toUpperCase());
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

    // S4-F1: latest ticket for booking — Feign-validate booking (no cross-service SQL).
    @Cacheable(value = "ticket-service::S4-F1", key = "#bookingId")
    public Ticket getLatestTicketForBooking(Long bookingId) {
        fetchBookingOr404(bookingId);
        return ticketRepository.findFirstByBookingIdOrderByIssuedAtDesc(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No tickets found for booking: " + bookingId));
    }

    public int getUsedTicketCount(Long bookingId) {
        return (int) ticketRepository.countByBookingIdAndStatus(bookingId, TicketStatus.USED);
    }

    // S4-F8 / S4-READ-DB: event ticket summary — LOCAL ONLY via denormalized tickets.eventId.
    @Cacheable(value = "ticket-service::S4-READ-DB::event-summary", key = "#eventId")
    public EventTicketSummaryDTO getEventTicketSummary(Long eventId) {
        EventAttendanceSummaryDTO local = computeEventAttendanceSummary(eventId);

        EventTicketSummaryDTO dto = new EventTicketSummaryDTO();
        dto.setEventId(eventId);
        dto.setTotalTickets(local.getTotalTickets() == null ? 0L : local.getTotalTickets().longValue());
        dto.setUsedTickets(local.getUsedTickets() == null ? 0L : local.getUsedTickets().longValue());
        dto.setValidTickets(local.getValidTickets() == null ? 0L : local.getValidTickets().longValue());
        dto.setAttendanceRate(local.getAttendanceRate() == null ? 0.0 : local.getAttendanceRate());
        dto.setLastCheckIn(local.getLastCheckIn());
        // Backward-compat fields consumed by sales-service Feign client
        dto.setTotalTicketsSold(ticketRepository.countByEventId(eventId));
        dto.setUsedCount(ticketRepository.countByEventIdAndStatus(eventId, TicketStatus.USED));
        return dto;
    }

    // S4-F3: nearby tickets — local VALID query + Feign booking + Feign venue-coords.
    @Cacheable(value = "ticket-service::S4-F3", key = "#lat + '::' + #lon + '::' + #radiusKm")
    public List<NearbyTicketDTO> findNearbyTickets(Double lat, Double lon, Double radiusKm) {
        List<Ticket> validTickets = ticketRepository.findAll().stream()
                .filter(t -> t.getStatus() == TicketStatus.VALID)
                .collect(Collectors.toList());

        Map<Long, double[]> coordsCache = new HashMap<>();
        Map<Long, String> nameCache = new HashMap<>();

        List<NearbyTicketDTO> result = new ArrayList<>();

        for (Ticket ticket : validTickets) {
            try {
                Long eventId = ticket.getEventId();
                if (eventId == null) {
                    BookingDTO booking = bookingServiceClient.getBooking(ticket.getBookingId());
                    eventId = booking.getEventId();
                }
                if (eventId == null) continue;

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

        result.sort(Comparator.comparingDouble(NearbyTicketDTO::getDistanceKm));
        return result;
    }

    // S4-F4: batch issue — Feign-validate booking, dedup codes, populate eventId, publish per-ticket.
    @Caching(evict = {
        @CacheEvict(value = "ticket-service::S4-F1", allEntries = true),
        @CacheEvict(value = "ticket-service::S4-F6", allEntries = true),
        @CacheEvict(value = "ticket-service::S4-F8", allEntries = true),
        @CacheEvict(value = "ticket-service::S4-READ-DB::event-summary", allEntries = true)
    })
    @Transactional
    public int batchIssueTickets(Long bookingId, List<CreateTicketRequest> ticketRequests) {
        BookingDTO booking = fetchBookingOr404(bookingId);
        Long eventId = booking.getEventId();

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
            t.setEventId(eventId);
            t.setAttendeeName(req.getAttendeeName());
            t.setTicketCode(req.getTicketCode());
            t.setStatus(TicketStatus.VALID);
            t.setMetadata(req.getMetadata());
            return t;
        }).collect(Collectors.toList());

        List<Ticket> saved = ticketRepository.saveAll(tickets);
        saved.forEach(this::publishTicketIssued);
        mongoEventLogger.onEvent("BATCH_ISSUED", Map.of("bookingId", bookingId, "count", saved.size()));
        return saved.size();
    }

    // S4-F9: unused tickets for upcoming events — local VALID query, group by eventId,
    // resolve event metadata via EventServiceClient (Feign), keep only UPCOMING.
    @Cacheable(value = "ticket-service::S4-F9", key = "'all'")
    public List<UnusedTicketDTO> findUnusedTicketsForUpcomingEvents() {
        List<Ticket> validTickets = ticketRepository.findValidTicketsWithEventId();

        Map<Long, EventDTO> upcomingCache = new HashMap<>();
        Set<Long> nonUpcoming = new HashSet<>();
        List<UnusedTicketDTO> tickets = new ArrayList<>();

        for (Ticket t : validTickets) {
            Long eventId = t.getEventId();
            if (eventId == null || nonUpcoming.contains(eventId)) continue;

            EventDTO event = upcomingCache.get(eventId);
            if (event == null) {
                try {
                    event = eventServiceClient.getEvent(eventId);
                } catch (FeignException.NotFound nf) {
                    nonUpcoming.add(eventId);
                    continue;
                } catch (FeignException e) {
                    log.warn("Skipping eventId {} for unused-upcoming due to Feign error: {}",
                            eventId, e.getMessage());
                    nonUpcoming.add(eventId);
                    continue;
                }
                if (event == null || !"UPCOMING".equalsIgnoreCase(event.getStatus())) {
                    nonUpcoming.add(eventId);
                    continue;
                }
                upcomingCache.put(eventId, event);
            }

            tickets.add(UnusedTicketDTO.builder()
                    .ticketId(t.getId())
                    .attendeeName(t.getAttendeeName())
                    .ticketCode(t.getTicketCode())
                    .bookingId(t.getBookingId())
                    .eventName(event.getName())
                    .eventDate(event.getEventDate())
                    .build());
        }

        return tickets;
    }

    // S4-F8: local-only attendance summary using denormalized tickets.eventId.
    @Cacheable(value = "ticket-service::S4-F8", key = "#eventId")
    public EventAttendanceSummaryDTO getEventAttendanceSummary(Long eventId) {
        EventAttendanceSummaryDTO summary = computeEventAttendanceSummary(eventId);
        if (summary.getTotalTickets() == null || summary.getTotalTickets() == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No tickets found for event: " + eventId);
        }
        return summary;
    }

    private EventAttendanceSummaryDTO computeEventAttendanceSummary(Long eventId) {
        List<Object[]> results = ticketRepository.getEventAttendanceSummaryByEventId(eventId);
        if (results == null || results.isEmpty()) {
            return EventAttendanceSummaryDTO.builder()
                    .eventId(eventId)
                    .totalTickets(0).usedTickets(0).validTickets(0)
                    .attendanceRate(0.0)
                    .build();
        }
        Object[] r = results.get(0);
        int total = r[0] == null ? 0 : ((Number) r[0]).intValue();
        int used  = r[1] == null ? 0 : ((Number) r[1]).intValue();
        int valid = r[2] == null ? 0 : ((Number) r[2]).intValue();
        LocalDateTime lastCheckIn = toLocalDateTime(r[3]);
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

    private static LocalDateTime toLocalDateTime(Object raw) {
        if (raw == null) return null;
        if (raw instanceof LocalDateTime ldt) return ldt;
        if (raw instanceof java.sql.Timestamp ts) return ts.toLocalDateTime();
        if (raw instanceof java.util.Date d) return new java.sql.Timestamp(d.getTime()).toLocalDateTime();
        return null;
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

    // ---- Feign + publisher helpers (kept inline to avoid extra classes) ----

    private BookingDTO fetchBookingOr404(Long bookingId) {
        try {
            BookingDTO dto = bookingServiceClient.getBooking(bookingId);
            if (dto == null) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found with id: " + bookingId);
            }
            return dto;
        } catch (FeignException.NotFound nf) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found with id: " + bookingId);
        } catch (FeignException e) {
            log.error("Feign error fetching booking {}: {}", bookingId, e.getMessage());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Booking service unavailable for id: " + bookingId);
        }
    }

    public void publishTicketIssued(Ticket t) {
        sendTicketEvent(RabbitMQConfig.TICKET_ISSUED_KEY,
                new TicketIssuedEvent(t.getId(), t.getBookingId(), t.getAttendeeName(), t.getTicketCode()));
    }

    public void publishTicketStatusChanged(Ticket t, String newStatus) {
        sendTicketEvent(RabbitMQConfig.TICKET_STATUS_CHANGED_KEY,
                new TicketStatusChangedEvent(t.getId(), t.getBookingId(), newStatus));
    }

    public void publishTicketCancelled(Ticket t) {
        sendTicketEvent(RabbitMQConfig.TICKET_CANCELLED_KEY,
                new TicketCancelledEvent(t.getId(), t.getBookingId()));
    }

    private void sendTicketEvent(String routingKey, Object payload) {
        try {
            rabbitTemplate.convertAndSend(RabbitMQConfig.TICKET_EXCHANGE, routingKey, payload);
        } catch (Exception e) {
            log.error("Failed to publish ticket event routingKey={} payload={}: {}",
                    routingKey, payload, e.getMessage(), e);
        }
    }
}
