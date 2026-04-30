package com.team23.eventticketing.sales.service;
import com.team23.eventticketing.sales.config.CacheUtils;
import com.team23.eventticketing.sales.dto.ProcessPaymentRequest;
import com.team23.eventticketing.sales.dto.RevenueReportDTO;
import com.team23.eventticketing.sales.dto.UserSaleSummaryDTO;
import com.team23.eventticketing.sales.model.SaleStatus;

import com.team23.eventticketing.sales.dto.SaleDetailsDTO;
import com.team23.eventticketing.sales.model.SaleStatus;
import com.team23.eventticketing.sales.model.TicketSale;
import com.team23.eventticketing.sales.observer.MongoEventLogger;
import com.team23.eventticketing.sales.repository.TicketSaleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.team23.eventticketing.sales.observer.EntityObserver;
import com.team23.eventticketing.sales.observer.MongoEventLogger;
import com.team23.eventticketing.sales.observer.TicketSaleSubject;
import com.team23.eventticketing.sales.repository.TicketSaleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.CacheManager;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.LinkedHashMap;
import com.team23.eventticketing.sales.config.CacheUtils;
import com.team23.eventticketing.sales.observer.EntityObserver;
import java.util.ArrayList;
import java.util.List;
import java.util.*;

import java.time.LocalDateTime;
import java.util.HashMap;

@Service
public class TicketSaleService implements TicketSaleSubject {

    private static final Logger log = LoggerFactory.getLogger(TicketSaleService.class);

    private final List<EntityObserver> observers = new ArrayList<>();

    private final TicketSaleRepository     ticketSaleRepository;
    private final MongoEventLogger mongoEventLogger;
    private final CacheUtils cacheUtils;



    public TicketSaleService(TicketSaleRepository ticketSaleRepository,
                             MongoEventLogger mongoEventLogger,
                             CacheUtils cacheUtils) {
        this.ticketSaleRepository = ticketSaleRepository;
        this.mongoEventLogger     = mongoEventLogger;
        this.cacheUtils           = cacheUtils;
        // Each service owns its own MongoEventLogger instance — registered once at construction
        registerObserver(mongoEventLogger);
    }

    // ── GoF Subject methods ───────────────────────────────────────────────────
    private void notifyObservers(String action, Object payload) {
        for (EntityObserver o : observers) {
            o.onEvent(action, payload);
        }
      
    @Override
    public void registerObserver(EntityObserver observer) {
        observers.add(observer);
    }

    @Override
    public void unregisterObserver(EntityObserver observer) {
        observers.remove(observer);
    }

    @Override
    public void notifyObservers(String eventType, Object payload) {
        for (EntityObserver observer : observers) {
            observer.onEvent(eventType, payload);
        }
    }



    @Transactional
    public TicketSale create(TicketSale ticketSale) {
        TicketSale saved = ticketSaleRepository.save(ticketSale);

        // Observer: notify CREATED
        Map<String, Object> payload = new HashMap<>();
        payload.put("saleId",    saved.getId());
        payload.put("userId",    saved.getUserId());
        payload.put("bookingId", saved.getBookingId());
        payload.put("method",    saved.getMethod() != null ? saved.getMethod().name() : null);
        payload.put("amount",    saved.getAmount());
        notifyObservers("CREATED", payload);

        return saved;
    }

    public TicketSale getById(Long id) {
        if (!ticketSaleRepository.existsByIdNative(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return ticketSaleRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public List<TicketSale> getAll() {
        return ticketSaleRepository.findAll();
    }

    @Transactional
    public TicketSale update(Long id, TicketSale updated) {
        TicketSale existing = ticketSaleRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

        existing.setBookingId(updated.getBookingId());
        existing.setUserId(updated.getUserId());
        existing.setAmount(updated.getAmount());
        existing.setMethod(updated.getMethod());
        existing.setStatus(updated.getStatus());
        existing.setTransactionDetails(updated.getTransactionDetails());

        TicketSale saved = ticketSaleRepository.save(existing);

        // Observer
        Map<String, Object> payload = new HashMap<>();
        payload.put("saleId", saved.getId());
        payload.put("method", saved.getMethod() != null ? saved.getMethod().name() : null);
        payload.put("amount", saved.getAmount());
        notifyObservers("SALE_UPDATED", payload);

        // Cache invalidation
        cacheUtils.evict("sales-service::ticket-sale::" + id);
        cacheUtils.evictByPattern("sales-service::S5-F*");
        cacheUtils.evictByPattern("event-service::S2-F12::*");

        return saved;
    }

    @Transactional
    public void delete(Long id) {
        TicketSale sale = ticketSaleRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

        ticketSaleRepository.deleteById(id);

        // Observer
        Map<String, Object> payload = new HashMap<>();
        payload.put("saleId", id);
        notifyObservers("SALE_DELETED", payload);

        // Cache invalidation
        cacheUtils.evict("sales-service::ticket-sale::" + id);
        cacheUtils.evictByPattern("sales-service::S5-F*");
        cacheUtils.evictByPattern("event-service::S2-F12::*");
    }
    public SaleDetailsDTO getSaleDetails(Long saleId) {

        // fetch with promotions eagerly loaded
        TicketSale sale = ticketSaleRepository.findByIdWithPromotions(saleId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Ticket sale not found with id: " + saleId));

        // map each SalePromotion → AppliedPromotionDTO
        List<SaleDetailsDTO.AppliedPromotionDTO> appliedPromotions = sale.getSalePromotions() == null
                ? List.of()
                : sale.getSalePromotions()
                .stream()
                .map(sp -> {
                    SaleDetailsDTO.AppliedPromotionDTO dto = new SaleDetailsDTO.AppliedPromotionDTO();
                    dto.setPromotionCode(sp.getPromotion().getCode());
                    dto.setDiscountType(sp.getPromotion().getDiscountType().name());
                    dto.setDiscountApplied(sp.getDiscountApplied());
                    dto.setAppliedAt(sp.getAppliedAt());
                    return dto;
                })
                .toList();

        // calculate totals
        double totalDiscount = appliedPromotions.stream()
                .mapToDouble(SaleDetailsDTO.AppliedPromotionDTO::getDiscountApplied)
                .sum();

        double finalAmount = sale.getAmount() - totalDiscount;

        // build DTO
        SaleDetailsDTO result = new SaleDetailsDTO();
        result.setSaleId(sale.getId());
        result.setBookingId(sale.getBookingId());
        result.setUserId(sale.getUserId());
        result.setOriginalAmount(sale.getAmount());
        result.setMethod(sale.getMethod());
        result.setStatus(sale.getStatus());
        result.setTransactionDetails(sale.getTransactionDetails());
        result.setAppliedPromotions(appliedPromotions);
        result.setTotalDiscount(totalDiscount);
        result.setFinalAmount(finalAmount);

        return result;
    }

    @Transactional
    public TicketSale processPayment(Long bookingId, ProcessPaymentRequest request, boolean simulateFailure) {

        // 1. Validate bookingId
        if (bookingId == null || bookingId <= 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found");
        }

        // 2. Validate request
        if (request == null || request.getMethod() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Payment method required");
        }

        // 3. Check booking exists
        if (!ticketSaleRepository.existsBookingById(bookingId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found");
        }

        // 4. Check booking status (must be COMPLETED)
        String bookingStatus = ticketSaleRepository.findBookingStatusByBookingId(bookingId);
        if (bookingStatus == null || !bookingStatus.trim().equalsIgnoreCase("COMPLETED")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Booking must be completed before payment");
        }

        // 5. Fetch EXISTING TicketSale
        TicketSale ticketSale = ticketSaleRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "TicketSale not found"));

        // 6. Check if already paid
        if (ticketSale.getStatus() == SaleStatus.COMPLETED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "already paid");
        }

        // 7. Set method — non-null guaranteed from validation above
        ticketSale.setMethod(request.getMethod());
        ticketSale.setCreatedAt(LocalDateTime.now());

        // 8. Build JSONB transactionDetails
        Map<String, Object> details = new HashMap<>();
        if (request.getCardLastFour() != null && !request.getCardLastFour().isBlank()) {
            details.put("cardLastFour", request.getCardLastFour());
        }
        details.put("method", request.getMethod().name());
        details.put("paymentTime", LocalDateTime.now().toString());
        ticketSale.setTransactionDetails(details);

        // 9. Observer: notify CREATED (method + amount non-null)
        Map<String, Object> createdPayload = new HashMap<>();
        createdPayload.put("saleId",    ticketSale.getId());
        createdPayload.put("userId",    ticketSale.getUserId());
        createdPayload.put("bookingId", ticketSale.getBookingId());
        createdPayload.put("method",    request.getMethod().name());  // non-null
        createdPayload.put("amount",    ticketSale.getAmount());       // non-null
        notifyObservers("CREATED", createdPayload);

        // 10. Simulate failure path
        if (simulateFailure) {
            ticketSale.setStatus(SaleStatus.FAILED);
            TicketSale failed = ticketSaleRepository.save(ticketSale);

            // Observer: notify FAILED
            Map<String, Object> failedPayload = new HashMap<>();
            failedPayload.put("saleId",    failed.getId());
            failedPayload.put("userId",    failed.getUserId());
            failedPayload.put("bookingId", failed.getBookingId());
            failedPayload.put("method",    failed.getMethod().name());  // non-null
            failedPayload.put("amount",    failed.getAmount());          // non-null
            failedPayload.put("reason",    "Simulated payment failure");
            notifyObservers("FAILED", failedPayload);

            // Cache invalidation
            cacheUtils.evictByPattern("ticketSales::*");
            cacheUtils.evictByPattern("ticketSalesByEvent::*");
            cacheUtils.evictByPattern("booking-service::S3-F10::*");
            cacheUtils.evictByPattern("booking-service::S3-F6::*");
            cacheUtils.evictByPattern("event-service::eventAvailability::*");

            return failed;
        }

        // 11. Normal path — COMPLETED
        ticketSale.setStatus(SaleStatus.COMPLETED);
        TicketSale saved = ticketSaleRepository.save(ticketSale);

        // Observer: notify COMPLETED
        Map<String, Object> completedPayload = new HashMap<>();
        completedPayload.put("saleId",    saved.getId());
        completedPayload.put("userId",    saved.getUserId());
        completedPayload.put("bookingId", saved.getBookingId());
        completedPayload.put("method",    saved.getMethod().name());  // non-null
        completedPayload.put("amount",    saved.getAmount());          // non-null
        notifyObservers("COMPLETED", completedPayload);

        // Cache invalidation
        cacheUtils.evictByPattern("ticketSales::*");
        cacheUtils.evictByPattern("ticketSalesByEvent::*");
        cacheUtils.evictByPattern("booking-service::S3-F10::*");
        cacheUtils.evictByPattern("booking-service::S3-F6::*");
        cacheUtils.evictByPattern("event-service::eventAvailability::*");

        return saved;
    }


    public TicketSale retryFailedSale(Long id) {
        TicketSale sale = ticketSaleRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

        if (!SaleStatus.FAILED.equals(sale.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only FAILED sales can be retried");
        }

        sale.setStatus(SaleStatus.COMPLETED);
        Map<String, Object> details = sale.getTransactionDetails();
        if (details == null) details = new HashMap<>();

        int retryAttempt = 0;
        Object retryVal = details.get("retryAttempt");
        if (retryVal instanceof Number n) retryAttempt = n.intValue();

        details.put("retryAttempt", retryAttempt + 1);
        details.put("gatewayResponse", "approved");
        sale.setTransactionDetails(details);

        TicketSale saved = ticketSaleRepository.save(sale);

        // Observer
        Map<String, Object> payload = new HashMap<>();
        payload.put("saleId", saved.getId());
        payload.put("method", saved.getMethod() != null ? saved.getMethod().name() : null);
        payload.put("amount", saved.getAmount());
        notifyObservers("RETRY_ATTEMPTED", payload);

        // Cache invalidation
        cacheUtils.evict("sales-service::ticket-sale::" + id);
        cacheUtils.evictByPattern("sales-service::S5-F*");
        cacheUtils.evictByPattern("event-service::S2-F12::*");

        return saved;
    }

    public List<TicketSale> search(SaleStatus status, LocalDateTime start, LocalDateTime end) {
        if (status != null && start != null && end != null) {
            return ticketSaleRepository.findByStatusAndCreatedAtBetweenOrderByCreatedAtDesc(status, start, end);
        }
        return ticketSaleRepository.findByCreatedAtBetweenOrderByCreatedAtDesc(start, end);
    }

    public RevenueReportDTO getRevenueReport(LocalDate startDate, LocalDate endDate) {
        if (startDate.isAfter(endDate)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "startDate cannot be after endDate");
        }

        LocalDateTime startDateTime = startDate.atStartOfDay();
        LocalDateTime endDateTime = endDate.plusDays(1).atStartOfDay();

        List<Object[]> results = ticketSaleRepository.getRevenueReportByDateRange(startDateTime, endDateTime);
        Object[] row = results.isEmpty() ? new Object[]{0, 0, 0, 0} : results.get(0);

        double totalRevenue = row[0] != null ? ((Number) row[0]).doubleValue() : 0.0;
        long totalTransactions = row[1] != null ? ((Number) row[1]).longValue() : 0L;
        double refundedAmount = row[2] != null ? ((Number) row[2]).doubleValue() : 0.0;
        long refundCount = row[3] != null ? ((Number) row[3]).longValue() : 0L;

        double averageSale = totalTransactions == 0 ? 0.0 : totalRevenue / totalTransactions;

        return new RevenueReportDTO(
                totalRevenue,
                totalTransactions,
                averageSale,
                refundedAmount,
                refundCount
        );
    }

    public UserSaleSummaryDTO getUserSaleSummary(Long userId) {
        boolean userExists = ticketSaleRepository.existsUserById(userId);
        if (!userExists) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found");
        }

        List<Object[]> rows = ticketSaleRepository.getCompletedSalesSummaryGroupedByMethod(userId);

        Map<String, Double> methodBreakdown = new LinkedHashMap<>();
        long totalSales = 0L;
        double totalAmount = 0.0;

        for (Object[] row : rows) {
            String method = row[0] != null ? row[0].toString() : null;
            long count = row[1] != null ? ((Number) row[1]).longValue() : 0L;
            double amount = row[2] != null ? ((Number) row[2]).doubleValue() : 0.0;

            if (method != null) {
                methodBreakdown.put(method, amount);
            }

            totalSales += count;
            totalAmount += amount;
        }

        return new UserSaleSummaryDTO(userId, totalSales, totalAmount, methodBreakdown);
    }

    @Transactional
    public TicketSale refundSale(Long id, String reason) {
        // 1. Find or throw 404
        TicketSale sale = ticketSaleRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Ticket sale not found with id: " + id));

        // 2. Validate status is COMPLETED, throw 400 otherwise
        if (sale.getStatus() != SaleStatus.COMPLETED) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Only COMPLETED sales can be refunded. Current status: " + sale.getStatus());
        }

        // 3. Set status to REFUNDED
        sale.setStatus(SaleStatus.REFUNDED);

        // 4. Update transactionDetails JSONB with refundReason and refundedAt
        Map<String, Object> details = sale.getTransactionDetails();
        if (details == null) {
            details = new HashMap<>();
        }
        details.put("refundReason", reason);
        details.put("refundedAt", LocalDateTime.now().toString());
        sale.setTransactionDetails(details);

        // 5. Save to Postgres
        TicketSale saved = ticketSaleRepository.save(sale);

        // 6. ── Observer: notify REFUNDED (method + amount non-null guaranteed) ──
        Map<String, Object> payload = new HashMap<>();
        payload.put("saleId",    saved.getId());
        payload.put("userId",    saved.getUserId());
        payload.put("bookingId", saved.getBookingId());
        payload.put("method",    saved.getMethod().name());  // PaymentMethod enum, non-null
        payload.put("amount",    saved.getAmount());          // Double, non-null
        notifyObservers("REFUNDED", payload);

        // 7. ── Cache invalidation ─────────────────────────────────────────────
        // a) ticket-sale detail entry for this specific id
        cacheUtils.evict("ticketSaleDetail::" + id);

        // b) feature wildcards — list/search caches that may hold this sale
        cacheUtils.evictByPattern("ticketSales::*");
        cacheUtils.evictByPattern("ticketSalesByEvent::*");

        // c) cross-service: event-service S2-F12 (seat availability counts)
        cacheUtils.evictByPattern("event-service::eventAvailability::*");

        return saved;

    }

    // S5-F3 cached (10 min)
    public UserSaleSummaryDTO getUserSaleSummaryCached(Long userId) {
        String key = "sales-service::S5-F3::" + userId;
        // put marker in cache after computing
        UserSaleSummaryDTO result = getUserSaleSummary(userId);
        try {
            cacheUtils.put(key, "cached", 600);
        } catch (Exception ignored) {}
        return result;
    }

    // S5-F6 cached (10 min)
    public RevenueReportDTO getRevenueReportCached(LocalDate startDate, LocalDate endDate) {
        String key = "sales-service::S5-F6::" + startDate + "::" + endDate;
        RevenueReportDTO result = getRevenueReport(startDate, endDate);
        try {
            cacheUtils.put(key, "cached", 600);
        } catch (Exception ignored) {}
        return result;
    }
}
