package com.team23.eventticketing.booking.service;

import com.team23.eventticketing.booking.dto.BookingCostEstimateDTO;
import com.team23.eventticketing.booking.dto.EventRecommendationDTO;
import com.team23.eventticketing.booking.messaging.publishers.BookingEventPublisher;
import com.team23.eventticketing.booking.model.Booking;
import com.team23.eventticketing.booking.model.BookingStatus;
import com.team23.eventticketing.booking.repository.BookingItemRepository;
import com.team23.eventticketing.booking.repository.BookingRepository;
import com.team23.eventticketing.contracts.dto.EventDTO;
import com.team23.eventticketing.contracts.dto.EventBookingRevenueDTO;
import com.team23.eventticketing.contracts.dto.UserDTO;
import com.team23.eventticketing.contracts.dto.BookingDTO;
import com.team23.eventticketing.contracts.events.BookingCancelledEvent;
import com.team23.eventticketing.contracts.events.BookingPlacedEvent;
import com.team23.eventticketing.contracts.feign.EventServiceClient;
import com.team23.eventticketing.contracts.feign.UserServiceClient;
import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.beans.factory.annotation.Autowired;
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
import com.team23.eventticketing.booking.adapter.BookingAnalyticsObjectArrayAdapter;
import com.team23.eventticketing.booking.config.CacheUtils;
import com.team23.eventticketing.booking.repository.AttendanceGraphClient;
import com.team23.eventticketing.booking.repository.UserNodeRepository;
import com.team23.eventticketing.booking.saga.SagaTriggerService;
import java.util.ArrayList;
import org.springframework.cache.annotation.Cacheable;
import java.util.HashMap;
import com.team23.eventticketing.contracts.dto.BookingSummaryDTO;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

@Service
public class BookingService {

    private static final Logger log = LoggerFactory.getLogger(BookingService.class);

    private final BookingRepository bookingRepository;
    private final BookingItemRepository bookingItemRepository;
    private final MongoEventLogger mongoEventLogger;
    private final BookingAnalyticsObjectArrayAdapter analyticsAdapter;
    private final UserNodeRepository userNodeRepository;
    private final AttendanceGraphClient attendanceGraphClient;
    private final CacheUtils cacheUtils;
    private final SagaTriggerService sagaTriggerService;
    private final BookingEventPublisher bookingEventPublisher;
    private final EventServiceClient eventClient;
    private final UserServiceClient userClient;
    private final List<EntityObserver> observers = new ArrayList<>();

    @Autowired
    public BookingService(BookingRepository bookingRepository,
                          BookingItemRepository bookingItemRepository,
                          MongoEventLogger mongoEventLogger,
                          BookingAnalyticsObjectArrayAdapter analyticsAdapter,
                          UserNodeRepository userNodeRepository,
                          AttendanceGraphClient attendanceGraphClient,
                          CacheUtils cacheUtils,
                          SagaTriggerService sagaTriggerService,
                          BookingEventPublisher bookingEventPublisher,
                          EventServiceClient eventClient,
                          UserServiceClient userClient) {
        this.bookingRepository = bookingRepository;
        this.bookingItemRepository = bookingItemRepository;
        this.mongoEventLogger = mongoEventLogger;
        this.analyticsAdapter = analyticsAdapter;
        this.userNodeRepository = userNodeRepository;
        this.attendanceGraphClient = attendanceGraphClient;
        this.cacheUtils = cacheUtils;
        this.sagaTriggerService = sagaTriggerService;
        this.bookingEventPublisher = bookingEventPublisher;
        this.eventClient = eventClient;
        this.userClient = userClient;
        this.observers.add(mongoEventLogger);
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
        log.info("Booking {} saved with status={}", saved.getId(), saved.getStatus());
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
        log.info("Booking {} saved with status={}", saved.getId(), saved.getStatus());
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
        // M3 (§5 S3-F3): replace native SQL avg(capacity) with Feign → event-service.
        // Per spec, an event with no sessions returns avgCapacity=0.0 (not 404).
        double avgCapacity;
        log.info("Calling event-service.getEventAvgCapacity with eventId={}", eventId);
        try {
            Double value = eventClient.getEventAvgCapacity(eventId).getAvgCapacity();
            avgCapacity = value == null ? 0.0 : value;
            log.info("event-service.getEventAvgCapacity returned successfully");
        } catch (FeignException.NotFound e) {
            log.warn("Feign call to event-service failed: event {} not found", eventId);
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found with id: " + eventId);
        } catch (FeignException e) {
            log.warn("Feign call to event-service failed: {}", e.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Event service temporarily unavailable");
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

        // M3: replace native SQL event check with Feign → event-service (§5 S3-F2)
        EventDTO event;
        log.info("Calling event-service.getEvent with eventId={}", eventId);
        try {
            event = eventClient.getEvent(eventId);
            log.info("event-service.getEvent returned successfully");
        } catch (FeignException.NotFound e) {
            log.warn("Feign call to event-service failed: event {} not found", eventId);
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found with id: " + eventId);
        } catch (FeignException e) {
            log.warn("Feign call to event-service failed: {}", e.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Event service temporarily unavailable");
        }
        if (!"UPCOMING".equals(event.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Event is not UPCOMING");
        }

        booking.setEventId(eventId);
        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setConfirmedAt(LocalDateTime.now());

        Booking saved = bookingRepository.save(booking);
        log.info("Booking {} saved with status={}", saved.getId(), saved.getStatus());

        bookingEventPublisher.publishBookingPlaced(
                new BookingPlacedEvent(saved.getId(), saved.getUserId(), saved.getEventId()));

        Map<String, Object> payload = new java.util.HashMap<>();
        payload.put("bookingId", saved.getId());
        payload.put("eventId", saved.getEventId());
        notifyObservers("BOOKING_CONFIRMED", payload);
        invalidateBookingCaches(saved.getId(), saved.getEventId());
        return saved;
    }

    /**
     * M3 saga trigger (§8.3). Delegates to SagaTriggerService which runs the
     * three Feign pre-checks and publishes booking.completed. M1's direct
     * ticket_sales insert is gone — sales-service consumes the event and
     * creates the PENDING TicketSale itself.
     */
    public Booking completeBooking(Long id) {
        Booking saved = sagaTriggerService.completeBooking(id);
        Map<String, Object> payload = new java.util.HashMap<>();
        payload.put("bookingId", saved.getId());
        payload.put("totalAmount", saved.getTotalAmount());
        notifyObservers("BOOKING_COMPLETED", payload);
        invalidateBookingCaches(saved.getId(), saved.getEventId());
        return saved;
    }

    /**
     * M3 publish-only cancel (§8.4). The direct UPDATE tickets is gone —
     * ticket-service consumes booking.cancelled and cancels its own rows.
     * sales-service consumes the same event and refunds any TicketSale.
     */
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
        Booking saved = bookingRepository.save(booking);
        log.info("Booking {} saved with status={}", saved.getId(), saved.getStatus());

        bookingEventPublisher.publishBookingCancelled(new BookingCancelledEvent(
                saved.getId(), saved.getUserId(), saved.getEventId(), "user_requested"));

        Map<String, Object> payload = new java.util.HashMap<>();
        payload.put("bookingId", saved.getId());
        notifyObservers("BOOKING_CANCELLED", payload);
        invalidateBookingCaches(saved.getId(), saved.getEventId());
    }

    @Transactional
    public Booking addItemsToBooking(Long bookingId, List<BookingItemRequest> requests) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found"));

        if (booking.getStatus() != BookingStatus.PENDING &&
                booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Cannot add items to this booking (status=" + booking.getStatus() + ")");
        }

        // M3 (§5 S3-F8): optional defensive Feign check — skip if no event attached.
        // Failures are best-effort and do not block the local add.
        if (booking.getEventId() != null) {
            try {
                EventDTO event = eventClient.getEvent(booking.getEventId());
                if (!"UPCOMING".equals(event.getStatus())) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "Cannot add items: event is not UPCOMING");
                }
            } catch (FeignException.NotFound e) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Cannot add items: event no longer exists");
            } catch (FeignException e) {
                // event-service unreachable — proceed (defensive only)
            }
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
        log.info("Booking {} saved with status={}", saved.getId(), saved.getStatus());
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
     * S3-F11 — Record User-Event Attendance (§10.3.2).
     * <p>Order of operations is fixed by spec:
     * 404 missing booking → 400 not COMPLETED → idempotency check (Neo4j) →
     * 400 null eventId → cross-service PG lookup → graph upsert → notify observer →
     * cache invalidation → 200.
     */
    @Transactional
    public Map<String, Object> recordAttendance(Long bookingId) {
        MDC.put("bookingId", String.valueOf(bookingId));
        try {
            // (b) 404 if booking not found
            Booking booking = bookingRepository.findById(bookingId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                            "Booking not found with id: " + bookingId));

            // (c) 400 if booking not in a saga-terminal state.
            // M2 path leaves the booking at COMPLETED; M3 saga path terminates at PAID
            // (spec §1 enum note + §8 happy-path diagram). Accept either.
            if (booking.getStatus() != BookingStatus.COMPLETED &&
                    booking.getStatus() != BookingStatus.PAID) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Can only record attendance for a COMPLETED or PAID booking");
            }

            // (d) idempotency check — Neo4j marker, not PG
            boolean alreadyRecorded;
            try {
                alreadyRecorded = attendanceGraphClient.isBookingRecorded(bookingId);
            } catch (Exception e) {
                // Neo4j is a soft dependency — if the graph is unreachable we cannot
                // safely record anything, so surface a 503-like 500 rather than
                // double-counting on retry.
                log.error("Neo4j idempotency check failed for booking {}: {}", bookingId, e.toString(), e);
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
            MDC.put("eventId", String.valueOf(eventId));

            // (f) M3 (§5 S3-F11): replace shared-DB native SQL with Feign reads.
            UserDTO user;
            log.info("Calling user-service.getUser with userId={}", booking.getUserId());
            try {
                user = userClient.getUser(booking.getUserId());
                log.info("user-service.getUser returned successfully");
            } catch (FeignException.NotFound e) {
                log.warn("Feign call to user-service failed: user {} not found", booking.getUserId());
                throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "User not found with id: " + booking.getUserId());
            } catch (FeignException e) {
                log.warn("Feign call to user-service failed: {}", e.getMessage());
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "User service temporarily unavailable");
            }
            EventDTO event;
            log.info("Calling event-service.getEvent with eventId={}", eventId);
            try {
                event = eventClient.getEvent(eventId);
                log.info("event-service.getEvent returned successfully");
            } catch (FeignException.NotFound e) {
                log.warn("Feign call to event-service failed: event {} not found", eventId);
                throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Event not found with id: " + eventId);
            } catch (FeignException e) {
                log.warn("Feign call to event-service failed: {}", e.getMessage());
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "Event service temporarily unavailable");
            }
            MDC.put("userId", String.valueOf(user.getId()));
            Long userId = user.getId();
            String userName = user.getName();
            String eventName = event.getName();
            String eventCategory = event.getCategory();

            // (g) atomic graph upsert
            attendanceGraphClient.upsertAttendance(userId, userName, eventId, eventName, eventCategory,
                    bookingId, LocalDateTime.now());

            // (h) Observer notify — only on the non-idempotent path (§10.3.2 step h)
            Map<String, Object> payload = new java.util.HashMap<>();
            payload.put("bookingId", bookingId);
            payload.put("userId", userId);
            payload.put("eventId", eventId);
            notifyObservers("INTERACTION_RECORDED", payload);

            // §4.4.4 invalidations:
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
        } finally {
            MDC.remove("bookingId");
            MDC.remove("eventId");
            MDC.remove("userId");
        }
    }

    @Cacheable(cacheNames = "booking-10min", key = "'booking-service::S3-F12::recommendations::' + #userId + '::' + #limit")
    public List<EventRecommendationDTO> getRecommendations(Long userId, int limit) {
        // M3 (§5 S3-F12): replace cross-service user/event SQL with Feign.
        try {
            userClient.getUser(userId);
        } catch (FeignException.NotFound e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found with id: " + userId);
        } catch (FeignException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "User service temporarily unavailable");
        }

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

        // Per-candidate Feign event enrichment (N calls — future optimization: batch endpoint).
        long enrichmentStart = System.currentTimeMillis();
        List<EventRecommendationDTO> results = new ArrayList<>();
        for (Map.Entry<Long, Long> entry : scoreByEventId.entrySet()) {
            Long eventId = entry.getKey();
            try {
                EventDTO event = eventClient.getEvent(eventId);
                results.add(new EventRecommendationDTO(
                        eventId,
                        event.getName(),
                        event.getCategory(),
                        event.getEventDate(),
                        entry.getValue()));
            } catch (FeignException e) {
                // skip missing/unreachable events — recommendation list is best-effort
            }
        }
        long elapsedMs = System.currentTimeMillis() - enrichmentStart;
        if (elapsedMs > 1000) {
            log.warn("Slow {} took {}ms", "S3-F12-enrichment", elapsedMs);
        }
        return results;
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

    public BookingSummaryDTO getUserBookingSummaryInternal(Long userId) {
        MDC.put("userId", String.valueOf(userId));
        try {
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
        } finally {
            MDC.remove("userId");
        }
    }

    public int getActiveBookingCountForUserInternal(Long userId) {
        MDC.put("userId", String.valueOf(userId));
        try {
            Integer count =
                    bookingRepository.countActiveBookingsByUserIdInternal(userId);

            return count == null ? 0 : count;
        } finally {
            MDC.remove("userId");
        }
    }

    public long getTotalBookingCountForUserInternal(
            Long userId,
            String status
    ) {
        MDC.put("userId", String.valueOf(userId));
        try {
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
        } finally {
            MDC.remove("userId");
        }
    }

    public BigDecimal getUserBookingTotalInternal(
            Long userId,
            String startDate,
            String endDate
    ) {
        MDC.put("userId", String.valueOf(userId));
        try {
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
        } finally {
            MDC.remove("userId");
        }
    }

    public EventBookingRevenueDTO getEventBookingRevenueInternal(
            Long eventId,
            String startDate,
            String endDate
    ) {
        MDC.put("eventId", String.valueOf(eventId));
        try {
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
        } finally {
            MDC.remove("eventId");
        }
    }

    public int getActiveBookingCountForEventInternal(Long eventId) {
        MDC.put("eventId", String.valueOf(eventId));
        try {
            Long count = bookingRepository.countActiveBookingsByEventId(eventId);
            return count == null ? 0 : count.intValue();
        } finally {
            MDC.remove("eventId");
        }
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
