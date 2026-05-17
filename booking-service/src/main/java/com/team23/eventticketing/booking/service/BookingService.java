package com.team23.eventticketing.booking.service;

import com.team23.eventticketing.booking.dto.BookingCostEstimateDTO;
import com.team23.eventticketing.booking.dto.EventRecommendationDTO;
import com.team23.eventticketing.booking.messaging.config.RabbitMQConfig;
import com.team23.eventticketing.booking.model.Booking;
import com.team23.eventticketing.booking.model.BookingStatus;
import com.team23.eventticketing.booking.repository.BookingItemRepository;
import com.team23.eventticketing.booking.repository.BookingRepository;
import org.springframework.http.HttpStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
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
import com.team23.eventticketing.booking.adapter.BookingAnalyticsObjectArrayAdapter;
import com.team23.eventticketing.booking.config.CacheUtils;
import com.team23.eventticketing.booking.repository.AttendanceGraphClient;
import com.team23.eventticketing.booking.repository.UserNodeRepository;
import java.util.ArrayList;
import org.springframework.cache.annotation.Cacheable;
import java.util.HashMap;
import com.team23.eventticketing.contracts.dto.BookingDTO;
import com.team23.eventticketing.contracts.dto.EventBookingRevenueDTO;
import com.team23.eventticketing.contracts.dto.BookingSummaryDTO;
import com.team23.eventticketing.contracts.dto.AvgCapacityDTO;
import com.team23.eventticketing.contracts.dto.EventDTO;
import com.team23.eventticketing.contracts.dto.UserDTO;
import com.team23.eventticketing.contracts.events.BookingCancelledEvent;
import com.team23.eventticketing.contracts.events.BookingCompletedEvent;
import com.team23.eventticketing.contracts.feign.EventServiceClient;
import com.team23.eventticketing.contracts.feign.TicketServiceClient;
import com.team23.eventticketing.contracts.feign.UserServiceClient;
import feign.FeignException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

@Service
public class BookingService {

    private final BookingRepository bookingRepository;
    private final BookingItemRepository bookingItemRepository;
    private final MongoEventLogger mongoEventLogger;
    private final BookingAnalyticsObjectArrayAdapter analyticsAdapter;
    private final UserNodeRepository userNodeRepository;
    private final AttendanceGraphClient attendanceGraphClient;
    private final CacheUtils cacheUtils;
    private final List<EntityObserver> observers = new ArrayList<>();
    private EventServiceClient eventServiceClient;
    private UserServiceClient userServiceClient;
    private TicketServiceClient ticketServiceClient;
    private RabbitTemplate rabbitTemplate;

    @Autowired
    public BookingService(BookingRepository bookingRepository,
                          BookingItemRepository bookingItemRepository,
                          MongoEventLogger mongoEventLogger,
                          BookingAnalyticsObjectArrayAdapter analyticsAdapter,
                          UserNodeRepository userNodeRepository,
                          AttendanceGraphClient attendanceGraphClient,
                          CacheUtils cacheUtils) {
        this.bookingRepository = bookingRepository;
        this.bookingItemRepository = bookingItemRepository;
        this.mongoEventLogger = mongoEventLogger;
        this.analyticsAdapter = analyticsAdapter;
        this.userNodeRepository = userNodeRepository;
        this.attendanceGraphClient = attendanceGraphClient;
        this.cacheUtils = cacheUtils;
        this.observers.add(mongoEventLogger);
    }

    public BookingService(BookingRepository bookingRepository,
                          BookingItemRepository bookingItemRepository,
                          CrossServiceWriter crossServiceWriter,
                          MongoEventLogger mongoEventLogger,
                          BookingAnalyticsObjectArrayAdapter analyticsAdapter,
                          UserNodeRepository userNodeRepository,
                          AttendanceGraphClient attendanceGraphClient,
                          CacheUtils cacheUtils) {
        this(bookingRepository, bookingItemRepository, mongoEventLogger, analyticsAdapter,
                userNodeRepository, attendanceGraphClient, cacheUtils);
    }

    @Autowired(required = false)
    public void setEventServiceClient(EventServiceClient eventServiceClient) {
        this.eventServiceClient = eventServiceClient;
    }

    @Autowired(required = false)
    public void setUserServiceClient(UserServiceClient userServiceClient) {
        this.userServiceClient = userServiceClient;
    }

    @Autowired(required = false)
    public void setTicketServiceClient(TicketServiceClient ticketServiceClient) {
        this.ticketServiceClient = ticketServiceClient;
    }

    @Autowired(required = false)
    public void setRabbitTemplate(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void register(EntityObserver observer) { observers.add(observer); }
    public void unregister(EntityObserver observer) { observers.remove(observer); }

    private void notifyObservers(String eventType, Object payload) {
        for (EntityObserver o : observers) o.onEvent(eventType, payload);
    }

    private void invalidateBookingCaches(Long bookingId, Long eventId) {
        if (bookingId != null) cacheUtils.evict("booking-service::booking::" + bookingId);
        cacheUtils.evictByPattern("booking-service::S3-F*::*");
        if (eventId != null) cacheUtils.evict("event-service::S2-F12::" + eventId);
    }

    @Transactional
    public Booking createBooking(Booking booking) {
        if (booking.getBookingDate() == null) {
            booking.setBookingDate(LocalDateTime.now());
        }
        Booking saved = bookingRepository.save(booking);
        Map<String, Object> payload = new java.util.HashMap<>();
        payload.put("bookingId", saved.getId());
        payload.put("userId", saved.getUserId());
        payload.put("eventId", saved.getEventId());
        payload.put("status", saved.getStatus() != null ? saved.getStatus().name() : null);
        notifyObservers("BOOKING_CREATED", payload);
        invalidateBookingCaches(saved.getId(), saved.getEventId());
        return saved;
    }

    @Cacheable(cacheNames = "booking-15min", key = "'booking-service::booking::' + #id")
    public Booking getBookingById(Long id) {
        return bookingRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Booking not found with id: " + id));
    }

    public BookingDTO getBookingDtoById(Long id) {
        return toBookingDTO(getBookingById(id));
    }

    public List<Booking> getAllBookings() {
        return bookingRepository.findAll();
    }

    @Transactional
    public Booking updateBooking(Long id, Booking booking) {
        Booking existing = bookingRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Booking not found with id: " + id));

        Long oldEventId = existing.getEventId();

        if (booking.getUserId() != null) existing.setUserId(booking.getUserId());
        if (booking.getEventId() != null) existing.setEventId(booking.getEventId());
        if (booking.getContactEmail() != null) existing.setContactEmail(booking.getContactEmail());
        if (booking.getStatus() != null) existing.setStatus(booking.getStatus());
        if (booking.getTotalAmount() != null) existing.setTotalAmount(booking.getTotalAmount());
        if (booking.getMetadata() != null) existing.setMetadata(booking.getMetadata());
        if (booking.getConfirmedAt() != null) existing.setConfirmedAt(booking.getConfirmedAt());

        Booking saved = bookingRepository.save(existing);
        Map<String, Object> payload = new java.util.HashMap<>();
        payload.put("bookingId", saved.getId());
        payload.put("status", saved.getStatus() != null ? saved.getStatus().name() : null);
        notifyObservers("BOOKING_UPDATED", payload);

        invalidateBookingCaches(saved.getId(), saved.getEventId());
        if (oldEventId != null && !oldEventId.equals(saved.getEventId())) {
            cacheUtils.evict("event-service::S2-F12::" + oldEventId);
        }
        return saved;
    }

    @Transactional
    public void deleteBooking(Long id) {
        Long eventId = bookingRepository.findById(id).map(Booking::getEventId).orElse(null);
        bookingRepository.deleteById(id);
        Map<String, Object> payload = new java.util.HashMap<>();
        payload.put("bookingId", id);
        notifyObservers("BOOKING_DELETED", payload);
        invalidateBookingCaches(id, eventId);
    }


    @Cacheable(cacheNames = "booking-10min",
            key = "'booking-service::S3-F6::' + #startDate + '::' + #endDate")
    public BookingAnalyticsDTO getAnalytics(LocalDateTime startDate, LocalDateTime endDate) {
        List<Object[]> results = bookingRepository.getAnalyticsData(startDate, endDate);
        return analyticsAdapter.adapt(results.get(0));
    }

    @Cacheable(cacheNames = "booking-5min",
            key = "'booking-service::S3-F1::' + (#status ?: 'NULL') + '::' + #startDate + '::' + #endDate")
    public List<Booking> searchByStatusAndDateRange(String status, LocalDateTime startDate, LocalDateTime endDate) {
        return bookingRepository.searchByStatusAndDateRange(status, startDate, endDate);
    }

    @Cacheable(cacheNames = "booking-5min",
            key = "'booking-service::S3-F3::' + #eventId + '::' + #ticketCount + '::' + #ticketTier")
    public BookingCostEstimateDTO getBookingCostEstimate(Long eventId, Integer ticketCount, String ticketTier) {
        Double avgCapacity = getEventAverageCapacity(eventId);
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

        return BookingCostEstimateDTO.builder()
                .ticketCost(ticketCost)
                .serviceFee(serviceFee)
                .estimatedTotal(estimatedTotal)
                .demandMultiplier(demandMultiplier)
                .build();
    }

    @Transactional
    public Booking confirmBooking(Long bookingId, Long eventId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found with id: " + bookingId));

        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Can only confirm a PENDING booking");
        }

        String eventStatus = getEventFromOwner(eventId).getStatus();
        if (!"UPCOMING".equals(eventStatus)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Event is not UPCOMING");
        }

        booking.setEventId(eventId);
        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setConfirmedAt(LocalDateTime.now());

        Booking saved = bookingRepository.save(booking);
        recordConfirmedAttendance(saved, eventId);
        Map<String, Object> payload = new java.util.HashMap<>();
        payload.put("bookingId", saved.getId());
        payload.put("eventId", saved.getEventId());
        notifyObservers("BOOKING_CONFIRMED", payload);
        invalidateBookingCaches(saved.getId(), saved.getEventId());
        return saved;
    }

    private void recordConfirmedAttendance(Booking booking, Long eventId) {
        if (attendanceGraphClient == null) {
            return;
        }
        try {
            UserDTO user = booking.getUserId() == null ? null : getUserFromOwner(booking.getUserId());
            EventDTO event = getEventFromOwner(eventId);
            attendanceGraphClient.upsertAttendance(
                    booking.getUserId(),
                    user == null || user.getName() == null ? "" : user.getName(),
                    eventId,
                    event.getName() == null ? "" : event.getName(),
                    event.getCategory() == null ? "" : event.getCategory(),
                    booking.getId(),
                    LocalDateTime.now());
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Recommendation graph unavailable: " + e.getMessage());
        }
    }

    @Transactional
    public Booking completeBooking(Long id) {
        Booking booking = bookingRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found with id: " + id));

        if (booking.getStatus() != BookingStatus.CHECKED_IN) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Can only complete a CHECKED_IN booking");
        }

        int usedTicketCount = getUsedTicketCountForBooking(id);
        booking.setStatus(BookingStatus.COMPLETED);

        if (booking.getTotalAmount() == null || booking.getTotalAmount() == 0) {
            List<BookingItem> items = bookingItemRepository.findByBookingId(booking.getId());
            double total = 0;
            for (BookingItem item : items) {
                total += item.getQuantity() * item.getUnitPrice();
            }
            booking.setTotalAmount(total);
        }

        bookingRepository.save(booking);
        publishBookingCompleted(booking);

        Map<String, Object> payload = new java.util.HashMap<>();
        payload.put("bookingId", booking.getId());
        payload.put("totalAmount", booking.getTotalAmount());
        payload.put("usedTicketCount", usedTicketCount);
        notifyObservers("BOOKING_COMPLETED", payload);
        invalidateBookingCaches(booking.getId(), booking.getEventId());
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
        publishBookingCancelled(booking, "booking cancelled");

        Map<String, Object> payload = new java.util.HashMap<>();
        payload.put("bookingId", booking.getId());
        notifyObservers("BOOKING_CANCELLED", payload);
        invalidateBookingCaches(booking.getId(), booking.getEventId());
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

        Booking saved = bookingRepository.save(booking);
        Map<String, Object> payload = new java.util.HashMap<>();
        payload.put("bookingId", saved.getId());
        payload.put("itemCount", requests.size());
        notifyObservers("ITEMS_ADDED", payload);
        invalidateBookingCaches(saved.getId(), saved.getEventId());
        return saved;
    }
    @Cacheable(cacheNames = "booking-5min",
            key = "'booking-service::S3-F5::' + #a0 + '::' + #a1")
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

    @Cacheable(cacheNames = "booking-10min",
            key = "'booking-service::S3-F9::' + #bookingId")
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

        return BookingDetailsDTO.builder()
                .bookingId(booking.getId())
                .userId(booking.getUserId())
                .eventId(booking.getEventId())
                .status(booking.getStatus().name())
                .totalAmount(booking.getTotalAmount())
                .metadata(booking.getMetadata())
                .items(itemDTOs)
                .totalItems(itemDTOs.size())
                .confirmedItems(confirmedCount)
                .build();
    }
    @Cacheable(cacheNames = "booking-10min",
            key = "'booking-service::S3-F10::' + #start + '::' + #end")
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

    /**
     * S3-F11 record user-event attendance.
     * Order: booking check, status check, graph idempotency, owner-service lookups,
     * graph upsert, observer notification, cache invalidation.
     */
    @Transactional
    public Map<String, Object> recordAttendance(Long bookingId) {
        // (b) 404 if booking not found
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Booking not found with id: " + bookingId));

        // (c) 400 if booking not COMPLETED
        if (booking.getStatus() != BookingStatus.COMPLETED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Can only record attendance for a COMPLETED booking");
        }

        // (d) idempotency check: Neo4j marker, not PostgreSQL.
        boolean alreadyRecorded;
        try {
            alreadyRecorded = attendanceGraphClient.isBookingRecorded(bookingId);
        } catch (Exception e) {
            // Neo4j is a soft dependency. If the graph is unreachable we cannot
            // safely record anything, so surface a 503-like 500 rather than
            // double-counting on retry.
            org.slf4j.LoggerFactory.getLogger(BookingService.class)
                    .error("Neo4j idempotency check failed for booking {}: {}", bookingId, e.toString(), e);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Recommendation graph unavailable: " + e.getMessage());
        }
        if (alreadyRecorded) {
            return Map.of(
                    "bookingId", bookingId,
                    "status", "ALREADY_RECORDED",
                    "message", "attendance previously recorded for this booking"
            );
        }

        // (e) 400 if booking has no eventId
        Long eventId = booking.getEventId();
        if (eventId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "booking has no associated event");
        }

        UserDTO user = getUserFromOwner(booking.getUserId());
        EventDTO event = getEventFromOwner(eventId);
        Long userId = user.getId();

        // (g) atomic graph upsert
        attendanceGraphClient.upsertAttendance(userId, user.getName(), eventId, event.getName(), event.getCategory(),
                bookingId, LocalDateTime.now());

        // (h) Observer notify only on the non-idempotent path.
        Map<String, Object> payload = new java.util.HashMap<>();
        payload.put("bookingId", bookingId);
        payload.put("userId", userId);
        payload.put("eventId", eventId);
        notifyObservers("INTERACTION_RECORDED", payload);

        // Cache invalidations:
        //   - S3-F11-specific: wildcard-invalidate S3-F12 recommendations
        //   - Universal observer rule: data-mutating writes to booking_events
        //     invalidate the corresponding S3-F10 analytics keys
        cacheUtils.evictByPattern("booking-service::S3-F12::*");
        cacheUtils.evictByPattern("booking-service::S3-F10::*");

        return Map.of(
                "bookingId", bookingId,
                "userId", userId,
                "eventId", eventId,
                "status", "RECORDED",
                "message", "attendance recorded successfully"
        );
    }

    @Cacheable(cacheNames = "booking-10min", key = "'booking-service::S3-F12::recommendations::' + #userId + '::' + #limit")
    public List<EventRecommendationDTO> getRecommendations(Long userId, int limit) {
        getUserFromOwner(userId);

        int effectiveLimit = Math.max(limit, 0);
        if (effectiveLimit == 0) {
            return List.of();
        }

        List<AttendanceGraphClient.RecommendationScore> scores =
                attendanceGraphClient.findRecommendationScores(userId, effectiveLimit);
        if (scores.isEmpty()) {
            return List.of();
        }

        Map<Long, Long> scoreByEventId = scores.stream()
                .collect(Collectors.toMap(
                        AttendanceGraphClient.RecommendationScore::eventId,
                        AttendanceGraphClient.RecommendationScore::score,
                        (left, right) -> left,
                        LinkedHashMap::new));

        List<Long> eventIds = new ArrayList<>(scoreByEventId.keySet());
        Map<Long, EventRecommendationDTO> detailsByEventId = new HashMap<>();

        for (Long eventId : eventIds) {
            EventDTO event = getEventFromOwner(eventId);
            detailsByEventId.put(eventId, new EventRecommendationDTO(
                    eventId,
                    event.getName(),
                    event.getCategory(),
                    event.getEventDate(),
                    scoreByEventId.get(eventId)));
        }

        return eventIds.stream()
                .map(detailsByEventId::get)
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    public BookingSummaryDTO getUserBookingSummaryInternal(Long userId) {

        Long totalBookings =
                bookingRepository.countByUserIdInternal(userId);

        Long completedBookings =
                bookingRepository.countByUserIdAndStatus(
                        userId,
                        BookingStatus.COMPLETED
                );

        Long cancelledBookings =
                bookingRepository.countByUserIdAndStatus(
                        userId,
                        BookingStatus.CANCELLED
                );

        Double totalSpentValue =
                bookingRepository.sumCompletedAmountByUserIdInternal(userId);

        Double averageValue =
                bookingRepository.avgCompletedAmountByUserIdInternal(userId);

        BigDecimal totalSpent =
                BigDecimal.valueOf(totalSpentValue == null ? 0.0 : totalSpentValue);

        BigDecimal averageBookingAmount =
                BigDecimal.valueOf(averageValue == null ? 0.0 : averageValue);

        BookingSummaryDTO dto = new BookingSummaryDTO();

        dto.setTotalBookings(
                totalBookings == null ? 0L : totalBookings
        );

        dto.setCompletedBookings(
                completedBookings == null ? 0L : completedBookings
        );

        dto.setCancelledBookings(
                cancelledBookings == null ? 0L : cancelledBookings
        );

        dto.setTotalSpent(totalSpent);

        dto.setAverageBookingAmount(averageBookingAmount);

        return dto;
    }

    public int getActiveBookingCountForUserInternal(Long userId) {

        Integer count =
                bookingRepository.countActiveBookingsByUserIdInternal(userId);

        return count == null ? 0 : count;
    }

    public long getTotalBookingCountForUserInternal(
            Long userId,
            String status
    ) {

        if (status == null || status.trim().isEmpty()) {

            Long count =
                    bookingRepository.countByUserIdInternal(userId);

            return count == null ? 0L : count;
        }

        BookingStatus bookingStatus;

        try {
            bookingStatus = BookingStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return 0L;
        }

        Long count =
                bookingRepository.countByUserIdAndStatus(
                        userId,
                        bookingStatus
                );

        return count == null ? 0L : count;
    }

    public BigDecimal getUserBookingTotalInternal(
            Long userId,
            String startDate,
            String endDate
    ) {

        LocalDate start = LocalDate.parse(startDate);
        LocalDate end = LocalDate.parse(endDate);

        LocalDateTime startDateTime = start.atStartOfDay();

        LocalDateTime endDateTime =
                end.atTime(23, 59, 59);

        Double total =
                bookingRepository.sumCompletedAmountByUserIdAndDateRangeInternal(
                        userId,
                        startDateTime,
                        endDateTime
                );

        return BigDecimal.valueOf(
                total == null ? 0.0 : total
        );
    }

    public EventBookingRevenueDTO getEventBookingRevenueInternal(
            Long eventId,
            String startDate,
            String endDate
    ) {

        LocalDate start = LocalDate.parse(startDate);
        LocalDate end = LocalDate.parse(endDate);

        if (start.isAfter(end)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "startDate must not be after endDate");
        }

        Object[] row = bookingRepository.getEventBookingRevenue(
                eventId,
                start.atStartOfDay(),
                end.atTime(23, 59, 59)
        );

        if (row != null && row.length == 1 && row[0] instanceof Object[] nested) {
            row = nested;
        }

        Long totalBookings = row == null || row[0] == null ? 0L : ((Number) row[0]).longValue();
        BigDecimal totalRevenue = toBigDecimal(row == null ? null : row[1]);
        BigDecimal averageBookingAmount = toBigDecimal(row == null ? null : row[2]);

        EventBookingRevenueDTO dto = new EventBookingRevenueDTO();
        dto.setTotalBookings(totalBookings);
        dto.setTotalRevenue(totalRevenue);
        dto.setAverageBookingAmount(averageBookingAmount);
        return dto;
    }

    public int getActiveBookingCountForEventInternal(Long eventId) {

        Long count = bookingRepository.countActiveBookingsByEventId(eventId);

        return count == null ? 0 : count.intValue();
    }

    private Double getEventAverageCapacity(Long eventId) {
        try {
            if (eventServiceClient == null) {
                return bookingRepository.findAverageSessionCapacityByEventId(eventId);
            }
            AvgCapacityDTO dto = eventServiceClient.getEventAvgCapacity(eventId);
            return dto == null ? null : dto.getAvgCapacity();
        } catch (ResponseStatusException e) {
            throw e;
        } catch (FeignException.NotFound e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No sessions found for event: " + eventId, e);
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Event service unavailable: " + e.getMessage(), e);
        }
    }

    private EventDTO getEventFromOwner(Long eventId) {
        try {
            if (eventServiceClient == null) {
                List<Map<String, Object>> rows = bookingRepository.findEventByIdNative(eventId);
                if (rows.isEmpty()) {
                    rows = bookingRepository.findEventForGraphById(eventId);
                }
                if (rows.isEmpty()) {
                    throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found with id: " + eventId);
                }
                Map<String, Object> row = rows.get(0);
                EventDTO dto = new EventDTO();
                Object id = row.get("id");
                dto.setId(id instanceof Number number ? number.longValue() : eventId);
                dto.setName((String) row.get("name"));
                Object category = row.get("category");
                dto.setCategory(category == null ? null : category.toString());
                Object status = row.get("status");
                dto.setStatus(status == null ? null : status.toString());
                return dto;
            }
            EventDTO event = eventServiceClient.getEvent(eventId);
            if (event == null) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found with id: " + eventId);
            }
            return event;
        } catch (ResponseStatusException e) {
            throw e;
        } catch (FeignException.NotFound e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found with id: " + eventId, e);
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Event service unavailable: " + e.getMessage(), e);
        }
    }

    private UserDTO getUserFromOwner(Long userId) {
        try {
            if (userServiceClient == null) {
                List<Map<String, Object>> rows = bookingRepository.findUserByIdNative(userId);
                if (rows.isEmpty()) {
                    throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found with id: " + userId);
                }
                Map<String, Object> row = rows.get(0);
                UserDTO dto = new UserDTO();
                Object id = row.get("id");
                dto.setId(id instanceof Number number ? number.longValue() : userId);
                dto.setName((String) row.get("name"));
                return dto;
            }
            UserDTO user = userServiceClient.getUser(userId);
            if (user == null) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found with id: " + userId);
            }
            return user;
        } catch (ResponseStatusException e) {
            throw e;
        } catch (FeignException.NotFound e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found with id: " + userId, e);
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "User service unavailable: " + e.getMessage(), e);
        }
    }

    private void publishBookingCompleted(Booking booking) {
        if (rabbitTemplate == null) {
            return;
        }
        rabbitTemplate.convertAndSend(
                RabbitMQConfig.BOOKING_EXCHANGE,
                RabbitMQConfig.BOOKING_COMPLETED_KEY,
                new BookingCompletedEvent(booking.getId(), booking.getUserId(), booking.getEventId(), booking.getTotalAmount())
        );
    }

    private int getUsedTicketCountForBooking(Long bookingId) {
        try {
            if (ticketServiceClient == null) {
                return 0;
            }
            return ticketServiceClient.getUsedTicketCount(bookingId);
        } catch (ResponseStatusException e) {
            throw e;
        } catch (FeignException.NotFound e) {
            return 0;
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Ticket service unavailable: " + e.getMessage(), e);
        }
    }

    private void publishBookingCancelled(Booking booking, String reason) {
        if (rabbitTemplate == null) {
            return;
        }
        rabbitTemplate.convertAndSend(
                RabbitMQConfig.BOOKING_EXCHANGE,
                RabbitMQConfig.BOOKING_CANCELLED_KEY,
                new BookingCancelledEvent(booking.getId(), booking.getUserId(), booking.getEventId(), reason)
        );
    }

    private BookingDTO toBookingDTO(Booking booking) {
        BookingDTO dto = new BookingDTO();
        dto.setId(booking.getId());
        dto.setUserId(booking.getUserId());
        dto.setEventId(booking.getEventId());
        dto.setStatus(booking.getStatus() == null ? null : booking.getStatus().name());
        dto.setTotalAmount(booking.getTotalAmount());
        dto.setBookingDate(booking.getBookingDate());
        dto.setConfirmedAt(booking.getConfirmedAt());
        return dto;
    }

    private BigDecimal toBigDecimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        if (value instanceof BigDecimal bigDecimal) {
            return bigDecimal.setScale(2, RoundingMode.HALF_UP);
        }
        return BigDecimal.valueOf(((Number) value).doubleValue()).setScale(2, RoundingMode.HALF_UP);
    }
}

