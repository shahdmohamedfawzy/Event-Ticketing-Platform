package com.team23.eventticketing.booking.service;

import com.team23.eventticketing.booking.dto.BookingCostEstimateDTO;
import com.team23.eventticketing.booking.dto.EventRecommendationDTO;
import com.team23.eventticketing.booking.model.Booking;
import com.team23.eventticketing.booking.model.BookingStatus;
import com.team23.eventticketing.booking.repository.BookingItemRepository;
import com.team23.eventticketing.booking.repository.BookingRepository;
import org.springframework.dao.InvalidDataAccessResourceUsageException;
import org.springframework.data.neo4j.core.Neo4jClient;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.team23.eventticketing.booking.dto.BookingAnalyticsDTO;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import com.team23.eventticketing.booking.dto.BookingItemRequest;
import com.team23.eventticketing.booking.model.BookingItem;
import com.team23.eventticketing.booking.model.BookingItemStatus;
import com.team23.eventticketing.booking.dto.BookingDetailsDTO;
import com.team23.eventticketing.booking.dto.BookingItemDTO;
import java.util.Comparator;
import java.util.stream.Collectors;
import com.team23.eventticketing.booking.dto.BookingAnalyticsDashboardDTO;
import java.util.LinkedHashMap;
import com.team23.eventticketing.booking.observer.MongoEventLogger;
import com.team23.eventticketing.booking.observer.EntityObserver;
import java.sql.Timestamp;
import java.util.ArrayList;
import org.springframework.cache.annotation.Cacheable;
import java.util.HashMap;

@Service
public class BookingService {

    private final BookingRepository bookingRepository;
    private final BookingItemRepository bookingItemRepository;
    private final CrossServiceWriter crossServiceWriter;
    private final MongoEventLogger mongoEventLogger;
    private final Neo4jClient neo4jClient;
    private final List<EntityObserver> observers = new ArrayList<>();

    public BookingService(BookingRepository bookingRepository,
                          BookingItemRepository bookingItemRepository,
                          CrossServiceWriter crossServiceWriter,
                          MongoEventLogger mongoEventLogger,
                          Neo4jClient neo4jClient) {
        this.bookingRepository = bookingRepository;
        this.bookingItemRepository = bookingItemRepository;
        this.crossServiceWriter = crossServiceWriter;
        this.mongoEventLogger = mongoEventLogger;
        this.neo4jClient = neo4jClient;
        this.observers.add(mongoEventLogger);
    }

    public void register(EntityObserver observer) { observers.add(observer); }
    public void unregister(EntityObserver observer) { observers.remove(observer); }

    private void notifyObservers(String eventType, Object payload) {
        for (EntityObserver o : observers) o.onEvent(eventType, payload);
    }

    @Transactional
    public Booking createBooking(Booking booking) {
        if (booking.getBookingDate() == null) {
            booking.setBookingDate(LocalDateTime.now());
        }
        return bookingRepository.save(booking);
    }

    public Booking getBookingById(Long id) {
        return bookingRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Booking not found with id: " + id));
    }

    public List<Booking> getAllBookings() {
        return bookingRepository.findAll();
    }

    @Transactional
    public Booking updateBooking(Long id, Booking booking) {
        Booking existing = bookingRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Booking not found with id: " + id));

        if (booking.getUserId() != null) existing.setUserId(booking.getUserId());
        if (booking.getEventId() != null) existing.setEventId(booking.getEventId());
        if (booking.getContactEmail() != null) existing.setContactEmail(booking.getContactEmail());
        if (booking.getStatus() != null) existing.setStatus(booking.getStatus());
        if (booking.getTotalAmount() != null) existing.setTotalAmount(booking.getTotalAmount());
        if (booking.getMetadata() != null) existing.setMetadata(booking.getMetadata());
        if (booking.getConfirmedAt() != null) existing.setConfirmedAt(booking.getConfirmedAt());

        return bookingRepository.save(existing);
    }

    @Transactional
    public void deleteBooking(Long id) {
        bookingRepository.deleteById(id);
    }


    public BookingAnalyticsDTO getAnalytics(LocalDateTime startDate, LocalDateTime endDate) {
        List<Object[]> results = bookingRepository.getAnalyticsData(startDate, endDate);
        Object[] row = results.get(0);

        long total = ((Number) row[0]).longValue();
        long completed = ((Number) row[1]).longValue();
        long cancelled = ((Number) row[2]).longValue();
        double revenue = ((Number) row[3]).doubleValue();

        double avg = completed > 0 ? revenue / completed : 0;
        double rate = total > 0 ? (completed * 100.0) / total : 0;

        return new BookingAnalyticsDTO(total, completed, cancelled, revenue, avg, rate);
    }

    public List<Booking> searchByStatusAndDateRange(String status, LocalDateTime startDate, LocalDateTime endDate) {
        return bookingRepository.searchByStatusAndDateRange(status, startDate, endDate);
    }

    public BookingCostEstimateDTO getBookingCostEstimate(Long eventId, Integer ticketCount, String ticketTier) {
        Double avgCapacity = bookingRepository.findAverageSessionCapacityByEventId(eventId);
        if (avgCapacity == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No sessions found for event: " + eventId);
        }

        double basePrice = avgCapacity / 10.0;
        double tierMultiplier;

        if (ticketTier.equalsIgnoreCase("VIP")){
            tierMultiplier = 2.5;
        }
        else {
            tierMultiplier = 1.0;
        }

        double ticketCost = basePrice * tierMultiplier * ticketCount;
        double serviceFee = ticketCost * 0.15;

        Long activeCount = bookingRepository.countActiveBookingsByEventId(eventId);
        double demandMultiplier;
        if (activeCount > 200) {

            demandMultiplier = 1.5;

        } else if (activeCount > 50) {

            demandMultiplier = 1.25;
            
        } else {
            demandMultiplier = 1.0;
            
        }

        double estimatedTotal = (ticketCost + serviceFee) * demandMultiplier;

        return new BookingCostEstimateDTO(ticketCost, serviceFee, estimatedTotal, demandMultiplier);
    }

    @Transactional
    public Booking confirmBooking(Long bookingId, Long eventId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found with id: " + bookingId));

        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Can only confirm a PENDING booking");
        }

        List<Map<String, Object>> eventResults = bookingRepository.findEventByIdNative(eventId);
        if (eventResults.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found with id: " + eventId);
        }

        String eventStatus = eventResults.get(0).get("status").toString();
        if (!"UPCOMING".equals(eventStatus)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Event is not UPCOMING");
        }

        booking.setEventId(eventId);
        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setConfirmedAt(LocalDateTime.now());

        Booking saved = bookingRepository.save(booking);

        neo4jClient.query("""
                MERGE (u:User {userId: $userId})
                MERGE (e:Event {eventId: $eventId})
                MERGE (u)-[:ATTENDED]->(e)
                """)
                .bind(saved.getUserId()).to("userId")
                .bind(eventId).to("eventId")
                .run();

        return saved;

    }

    @Transactional
    public Booking completeBooking(Long id) {
        Booking booking = bookingRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found with id: " + id));

        if (booking.getStatus() != BookingStatus.CHECKED_IN) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Can only complete a CHECKED_IN booking");
        }

        booking.setStatus(BookingStatus.COMPLETED);
        bookingRepository.save(booking);

        if (booking.getTotalAmount() == null || booking.getTotalAmount() == 0) {
            List<BookingItem> items = bookingItemRepository.findByBookingId(booking.getId());
            double total = 0;
            for (BookingItem item : items) {
                total += item.getQuantity() * item.getUnitPrice();
            }
            booking.setTotalAmount(total);
        }

        bookingRepository.save(booking);

        try {
            crossServiceWriter.createPendingTicketSale(
                    booking.getId(), booking.getUserId(), booking.getTotalAmount());
        } catch (InvalidDataAccessResourceUsageException missingTable) {
            // ticket_sales table doesn't exist — sales-service hasn't deployed its schema
         
        }

        return booking;
    }

        @Transactional
        public void cancelBooking(Long id) {
            Booking booking = bookingRepository.findById(id)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found"));

            if (booking.getStatus() != BookingStatus.PENDING &&
                    booking.getStatus() != BookingStatus.CONFIRMED) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Only PENDING or CONFIRMED bookings can be cancelled");
            }

            booking.setStatus(BookingStatus.CANCELLED);
            bookingRepository.save(booking);
            try {
                crossServiceWriter.cancelValidTickets(id);
            } catch (InvalidDataAccessResourceUsageException missingTable) {
                // tickets table doesn't exist — ticket-service hasn't deployed its schema
              
            }
        }

    @Transactional
    public Booking addItemsToBooking(Long bookingId, List<BookingItemRequest> requests) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found"));

        if (booking.getStatus() == BookingStatus.COMPLETED ||
                booking.getStatus() == BookingStatus.CANCELLED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Cannot add items to this booking");
        }

        for (BookingItemRequest req : requests) {
            if (req.getSessionId() == null || req.getSessionTitle() == null ||
                    req.getQuantity() == null || req.getUnitPrice() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Missing required item fields");
            }
        }

        int maxOrder = bookingItemRepository.findMaxEventOrder(bookingId);

        for (BookingItemRequest req : requests) {
            BookingItem item = new BookingItem();
            item.setEventOrder(++maxOrder);
            item.setSessionId(req.getSessionId());
            item.setSessionTitle(req.getSessionTitle());
            item.setQuantity(req.getQuantity());
            item.setUnitPrice(req.getUnitPrice());
            item.setStatus(BookingItemStatus.RESERVED);
            item.setMetadata(req.getMetadata());
            item.setBooking(booking);
            booking.getBookingItems().add(item);
        }

        return bookingRepository.save(booking);
    }
    public List<Booking> filterByMetadata(String key, String value) {
        if (key == null || key.isBlank() || value == null || value.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Key and value must not be blank");
        }
        return bookingRepository.findByMetadataKeyValue(key, value);
    }

    public List<BookingItem> getBookingItems(Long bookingId) {
        if (!bookingRepository.existsById(bookingId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found with id: " + bookingId);
        }
        return bookingItemRepository.findByBookingId(bookingId);
    }

    public BookingDetailsDTO getBookingDetails(Long bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found"));

        List<BookingItem> items = booking.getBookingItems()
                .stream()
                .sorted(Comparator.comparingInt(BookingItem::getEventOrder))
                .collect(Collectors.toList());

        long confirmedCount = items.stream()
                .filter(i -> i.getStatus() == BookingItemStatus.CONFIRMED)
                .count();

        List<BookingItemDTO> itemDTOs = items.stream()
                .map(i -> new BookingItemDTO(i.getId(), i.getEventOrder(), i.getSessionTitle(),
                        i.getQuantity(), i.getUnitPrice(), i.getStatus().name(), i.getMetadata()))
                .collect(Collectors.toList());

        return new BookingDetailsDTO(booking.getId(), booking.getUserId(), booking.getEventId(),
                booking.getStatus().name(), booking.getTotalAmount(), booking.getMetadata(),
                itemDTOs, itemDTOs.size(), confirmedCount);
    }
    @Cacheable(value = "booking-service", key = "'S3-F10::' + #start + '_' + #end")
    public BookingAnalyticsDashboardDTO getAnalyticsDashboard(LocalDateTime start, LocalDateTime end) {
        List<Object[]> results = bookingRepository.getDashboardData(start, end);
        Object[] row = results.get(0);

        long total      = ((Number) row[0]).longValue();
        double revenue  = ((Number) row[1]).doubleValue();
        long completed  = ((Number) row[2]).longValue();
        long confirmed  = ((Number) row[3]).longValue();
        long checkedIn  = ((Number) row[4]).longValue();
        long cancelled  = ((Number) row[5]).longValue();
        long pending    = ((Number) row[6]).longValue();

        double avgValue       = completed > 0 ? revenue / completed : 0.0;
        long converted        = completed + confirmed + checkedIn;
        double conversionRate = total > 0 ? (double) converted / total : 0.0;

        Map<String, Long> byStatus = new LinkedHashMap<>();
        byStatus.put("PENDING", pending);
        byStatus.put("CONFIRMED", confirmed);
        byStatus.put("CHECKED_IN", checkedIn);
        byStatus.put("COMPLETED", completed);
        byStatus.put("CANCELLED", cancelled);

        return BookingAnalyticsDashboardDTO.builder()
                .totalBookings(total)
                .totalRevenue(revenue)
                .averageBookingValue(avgValue)
                .conversionRate(conversionRate)
                .bookingsByStatus(byStatus)
                .build();
    }

    public void logAnalyticsViewed() {
        try {
            Map<String, Object> payload = new java.util.HashMap<>();
            payload.put("source", "S3-F10");
            payload.put("bookingId", 0L);
            notifyObservers("ANALYTICS_VIEWED", payload);
        } catch (Exception e) {
            // soft dependency
        }
    }

    @Cacheable(value = "booking-service", key = "'S3-F12::recommendations::' + #userId + '::' + #limit")
    public List<EventRecommendationDTO> getRecommendations(Long userId, int limit) {
        if (bookingRepository.countUserById(userId) == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found with id: " + userId);
        }

        int effectiveLimit = Math.max(limit, 0);
        if (effectiveLimit == 0) {
            return List.of();
        }

        List<RecommendationScore> scores = neo4jClient.query("""
                MATCH (target:User {userId: $userId})-[:ATTENDED]->(shared:Event)<-[:ATTENDED]-(similar:User)
                MATCH (similar)-[:ATTENDED]->(recommended:Event)
                WHERE NOT (target)-[:ATTENDED]->(recommended)
                RETURN recommended.eventId AS eventId, count(DISTINCT similar) AS score
                ORDER BY score DESC, eventId ASC
                LIMIT $limit
                """)
                .bind(userId).to("userId")
                .bind(effectiveLimit).to("limit")
                .fetchAs(RecommendationScore.class)
                .mappedBy((typeSystem, record) -> new RecommendationScore(
                        record.get("eventId").asLong(),
                        record.get("score").asLong()))
                .all()
                .stream()
                .toList();

        if (scores.isEmpty()) {
            return List.of();
        }

        Map<Long, Long> scoreByEventId = scores.stream()
                .collect(Collectors.toMap(
                        RecommendationScore::eventId,
                        RecommendationScore::score,
                        (left, right) -> left,
                        LinkedHashMap::new));

        List<Long> eventIds = new ArrayList<>(scoreByEventId.keySet());
        Map<Long, EventRecommendationDTO> detailsByEventId = new HashMap<>();

        for (Object[] row : bookingRepository.findRecommendationEventDetails(eventIds)) {
            Long eventId = toLong(row[0]);
            detailsByEventId.put(eventId, new EventRecommendationDTO(
                    eventId,
                    (String) row[1],
                    row[2] == null ? null : row[2].toString(),
                    toLocalDateTime(row[3]),
                    scoreByEventId.get(eventId)));
        }

        return eventIds.stream()
                .map(detailsByEventId::get)
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    private Long toLong(Object value) {
        return value instanceof Number number ? number.longValue() : Long.valueOf(value.toString());
    }

    private LocalDateTime toLocalDateTime(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof LocalDateTime localDateTime) {
            return localDateTime;
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toLocalDateTime();
        }
        return LocalDateTime.parse(value.toString());
    }

    private record RecommendationScore(Long eventId, Long score) {
    }
}
