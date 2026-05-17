package com.team23.eventticketing.sales.service;

import com.team23.eventticketing.sales.config.CacheUtils;
import com.team23.eventticketing.sales.dto.*;
import com.team23.eventticketing.sales.model.SaleStatus;
import com.team23.eventticketing.sales.model.TicketSale;
import com.team23.eventticketing.sales.observer.EntityObserver;
import com.team23.eventticketing.sales.observer.MongoEventLogger;
import com.team23.eventticketing.sales.observer.TicketSaleSubject;
import com.team23.eventticketing.sales.repository.TicketSaleRepository;
import org.springframework.cache.annotation.Cacheable;
import com.team23.eventticketing.sales.strategy.RefundRequest;
import com.team23.eventticketing.sales.strategy.RefundResult;
import com.team23.eventticketing.sales.strategy.RefundStrategy;
import com.team23.eventticketing.sales.strategy.RefundStrategySelector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import com.team23.eventticketing.contracts.dto.BookingDTO;
import com.team23.eventticketing.contracts.dto.EventDTO;
import com.team23.eventticketing.contracts.dto.UserDTO;
import com.team23.eventticketing.contracts.events.PaymentCompletedEvent;
import com.team23.eventticketing.contracts.events.PaymentFailedEvent;
import com.team23.eventticketing.contracts.feign.BookingServiceClient;
import com.team23.eventticketing.contracts.feign.EventServiceClient;
import com.team23.eventticketing.contracts.feign.UserServiceClient;
import com.team23.eventticketing.sales.messaging.publishers.PaymentEventPublisher;
import feign.FeignException;
import java.math.BigDecimal;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class TicketSaleService implements TicketSaleSubject {

    private static final Logger log = LoggerFactory.getLogger(TicketSaleService.class);

    private final List<EntityObserver> observers = new ArrayList<>();

    private final TicketSaleRepository ticketSaleRepository;
    private final MongoEventLogger mongoEventLogger;
    private final CacheUtils cacheUtils;
    private final BookingServiceClient bookingServiceClient;
    private final EventServiceClient eventServiceClient;
    private final UserServiceClient userServiceClient;
    private final PaymentEventPublisher paymentEventPublisher;

    public TicketSaleService(TicketSaleRepository ticketSaleRepository,
                             MongoEventLogger mongoEventLogger,
                             CacheUtils cacheUtils,
                             BookingServiceClient bookingServiceClient,
                             EventServiceClient eventServiceClient,
                             UserServiceClient userServiceClient,
                             PaymentEventPublisher paymentEventPublisher) {

        this.ticketSaleRepository = ticketSaleRepository;
        this.mongoEventLogger = mongoEventLogger;
        this.cacheUtils = cacheUtils;
        this.bookingServiceClient = bookingServiceClient;
        this.eventServiceClient = eventServiceClient;
        this.userServiceClient = userServiceClient;
        this.paymentEventPublisher = paymentEventPublisher;

        registerObserver(mongoEventLogger);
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

        Map<String, Object> payload = new HashMap<>();
        payload.put("saleId",    saved.getId());
        payload.put("userId",    saved.getUserId());
        payload.put("bookingId", saved.getBookingId());
        payload.put("method",    saved.getMethod() != null ? saved.getMethod().name() : null);
        payload.put("amount",    saved.getAmount());
        notifyObservers("CREATED", payload);

        return saved;
    }

    @Cacheable(value = "sales-service::ticket-sale", key = "#id")
    public TicketSale getById(Long id) {
        if (!ticketSaleRepository.existsByBookingId(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        TicketSale ticketSale = ticketSaleRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (ticketSale.getSalePromotions() != null) {
            ticketSale.setSalePromotions(new java.util.ArrayList<>(ticketSale.getSalePromotions()));
        }
        return ticketSale;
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

        Map<String, Object> payload = new HashMap<>();
        payload.put("saleId", saved.getId());
        payload.put("method", saved.getMethod() != null ? saved.getMethod().name() : null);
        payload.put("amount", saved.getAmount());
        notifyObservers("SALE_UPDATED", payload);

        cacheUtils.evict("sales-service::ticket-sale::" + id);
        cacheUtils.evictByPattern("sales-service::S5-F10::*");
            cacheUtils.evictByPattern("sales-service::S5-F11::*");
            cacheUtils.evictByPattern("sales-service::ticket-sale::*");
        cacheUtils.evictByPattern("event-service::S2-F12::*");

        return saved;
    }

    @Transactional
    public void delete(Long id) {
        ticketSaleRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

        ticketSaleRepository.deleteById(id);

        Map<String, Object> payload = new HashMap<>();
        payload.put("saleId", id);
        notifyObservers("SALE_DELETED", payload);

        cacheUtils.evict("sales-service::ticket-sale::" + id);
        cacheUtils.evictByPattern("sales-service::S5-F10::*");
            cacheUtils.evictByPattern("sales-service::S5-F11::*");
            cacheUtils.evictByPattern("sales-service::ticket-sale::*");
        cacheUtils.evictByPattern("event-service::S2-F12::*");
    }

    public SaleDetailsDTO getSaleDetails(Long saleId) {

        TicketSale sale = ticketSaleRepository.findByIdWithPromotions(saleId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Ticket sale not found with id: " + saleId));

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

        double totalDiscount = appliedPromotions.stream()
                .mapToDouble(SaleDetailsDTO.AppliedPromotionDTO::getDiscountApplied)
                .sum();

        java.math.BigDecimal finalAmount = sale.getAmount().subtract(java.math.BigDecimal.valueOf(totalDiscount));

        SaleDetailsDTO result = new SaleDetailsDTO();
        result.setSaleId(sale.getId());
        result.setBookingId(sale.getBookingId());
        result.setUserId(sale.getUserId());
        result.setOriginalAmount(sale.getAmount().doubleValue());
        result.setMethod(sale.getMethod());
        result.setStatus(sale.getStatus());
        result.setTransactionDetails(sale.getTransactionDetails());
        result.setAppliedPromotions(appliedPromotions);
        result.setTotalDiscount(totalDiscount);
        result.setFinalAmount(finalAmount.doubleValue());

        return result;
    }

    @Transactional
    public TicketSale processPayment(Long bookingId,
                                     ProcessPaymentRequest request,
                                     boolean simulateFailure) {

        if (bookingId == null || bookingId <= 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found");
        }

        if (request == null || request.getMethod() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Payment method required");
        }

        BookingDTO booking;

        try {
            booking = bookingServiceClient.getBooking(bookingId);
        } catch (FeignException.NotFound e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found");
        } catch (FeignException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "booking-service unavailable: " + e.status() + " " + e.contentUTF8());
        }

        if (booking.getStatus() == null ||
                !booking.getStatus().equalsIgnoreCase("PAYMENT_PENDING")) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Booking must be PAYMENT_PENDING before payment"
            );
        }

        TicketSale ticketSale = ticketSaleRepository
                .findByBookingIdAndStatus(bookingId, SaleStatus.PENDING)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "PENDING TicketSale not found"));

        ticketSale.setMethod(request.getMethod());

        Map<String, Object> details = ticketSale.getTransactionDetails() != null
                ? new HashMap<>(ticketSale.getTransactionDetails())
                : new HashMap<>();

        if (request.getCardLastFour() != null &&
                !request.getCardLastFour().isBlank()) {

            details.put("cardLastFour", request.getCardLastFour());
        }
        details.put("method", request.getMethod().name());
        details.put("paymentTime", LocalDateTime.now().toString());

        ticketSale.setTransactionDetails(details);

        if (simulateFailure) {

            ticketSale.setStatus(SaleStatus.FAILED);

            TicketSale failed = ticketSaleRepository.save(ticketSale);

            paymentEventPublisher.publishPaymentFailed(
                    new PaymentFailedEvent(
                            failed.getId(),
                            bookingId,
                            "Simulated payment failure"
                    )
            );

            Map<String, Object> failedPayload = new HashMap<>();
            failedPayload.put("saleId", failed.getId());
            failedPayload.put("bookingId", failed.getBookingId());
            failedPayload.put("amount", failed.getAmount());
            failedPayload.put("reason", "Simulated payment failure");

            notifyObservers("FAILED", failedPayload);

            cacheUtils.evictByPattern("sales-service::S5-F10::*");
            cacheUtils.evictByPattern("sales-service::S5-F11::*");
            cacheUtils.evictByPattern("sales-service::ticket-sale::*");

            return failed;
        }

        ticketSale.setStatus(SaleStatus.COMPLETED);

        TicketSale saved = ticketSaleRepository.save(ticketSale);

        paymentEventPublisher.publishPaymentCompleted(
                new PaymentCompletedEvent(
                        saved.getId(),
                        bookingId,
                        saved.getAmount()
                )
        );

        Map<String, Object> completedPayload = new HashMap<>();
        completedPayload.put("saleId", saved.getId());
        completedPayload.put("bookingId", saved.getBookingId());
        completedPayload.put("amount", saved.getAmount());

        notifyObservers("COMPLETED", completedPayload);

        cacheUtils.evictByPattern("sales-service::S5-F10::*");
            cacheUtils.evictByPattern("sales-service::S5-F11::*");
            cacheUtils.evictByPattern("sales-service::ticket-sale::*");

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

        Map<String, Object> payload = new HashMap<>();
        payload.put("saleId", saved.getId());
        payload.put("method", saved.getMethod() != null ? saved.getMethod().name() : null);
        payload.put("amount", saved.getAmount());
        notifyObservers("RETRY_ATTEMPTED", payload);

        cacheUtils.evict("sales-service::ticket-sale::" + id);
        cacheUtils.evictByPattern("sales-service::S5-F10::*");
            cacheUtils.evictByPattern("sales-service::S5-F11::*");
            cacheUtils.evictByPattern("sales-service::ticket-sale::*");
        cacheUtils.evictByPattern("event-service::S2-F12::*");

        return saved;
    }

    public List<TicketSale> search(SaleStatus status, LocalDateTime start, LocalDateTime end) {
        if (start != null && end != null && start.isAfter(end)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "startDate must not be after endDate");
        }
        if (status != null && start != null && end != null) {
            return ticketSaleRepository.findByStatusNativeAndCreatedAtBetween(status.name(), start, end);
        }
        if (start != null && end != null) {
            return ticketSaleRepository.findByCreatedAtBetweenOrderByCreatedAtDesc(start, end);
        }
        return ticketSaleRepository.findAll();
    }

    public RevenueReportDTO getRevenueReport(LocalDate startDate, LocalDate endDate) {
        if (startDate.isAfter(endDate)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "startDate cannot be after endDate");
        }

        LocalDateTime startDateTime = startDate.atStartOfDay();
        LocalDateTime endDateTime = endDate.plusDays(1).atStartOfDay();

        List<Object[]> results = ticketSaleRepository.getRevenueReportByDateRange(startDateTime, endDateTime);
        Object[] row = results.isEmpty() ? new Object[]{0, 0, 0, 0} : results.get(0);

        double totalRevenue      = row[0] != null ? ((Number) row[0]).doubleValue() : 0.0;
        long totalTransactions   = row[1] != null ? ((Number) row[1]).longValue()   : 0L;
        double refundedAmount    = row[2] != null ? ((Number) row[2]).doubleValue() : 0.0;
        long refundCount         = row[3] != null ? ((Number) row[3]).longValue()   : 0L;

        double averageSale = totalTransactions == 0 ? 0.0 : totalRevenue / totalTransactions;

        return new RevenueReportDTO(totalRevenue, totalTransactions, averageSale, refundedAmount, refundCount);
    }

    public UserSaleSummaryDTO getUserSaleSummary(Long userId) {
        try {
            UserDTO user = userServiceClient.getUser(userId);

            if (user == null || user.getId() == null) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found");
            }

        } catch (FeignException.NotFound e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found");

        } catch (FeignException e) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "user-service unavailable"
            );
        }

        List<Object[]> rows = ticketSaleRepository.getCompletedSalesSummaryGroupedByMethod(userId);

        Map<String, Double> methodBreakdown = new LinkedHashMap<>();
        long totalSales = 0L;
        double totalAmount = 0.0;

        for (Object[] row : rows) {
            String method = row[0] != null ? row[0].toString() : null;
            long count    = row[1] != null ? ((Number) row[1]).longValue()   : 0L;
            double amount = row[2] != null ? ((Number) row[2]).doubleValue() : 0.0;

            if (method != null) methodBreakdown.put(method, amount);
            totalSales  += count;
            totalAmount += amount;
        }

        return new UserSaleSummaryDTO(userId, totalSales, totalAmount, methodBreakdown);
    }

    @Transactional
    public TicketSale refundSale(Long id, String reason) {
        TicketSale sale = ticketSaleRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Ticket sale not found with id: " + id));

        if (sale.getStatus() != SaleStatus.COMPLETED) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Only COMPLETED sales can be refunded. Current status: " + sale.getStatus());
        }

        sale.setStatus(SaleStatus.REFUNDED);

        Map<String, Object> details = sale.getTransactionDetails();
        if (details == null) details = new HashMap<>();
        details.put("refundReason", reason);
        details.put("refundedAt", LocalDateTime.now().toString());
        sale.setTransactionDetails(details);

        return ticketSaleRepository.save(sale);
    }

    @Transactional
    public RefundWindowResult processRefundWithWindowPolicy(Long saleId, RefundWindowRequest request) {

        TicketSale sale = ticketSaleRepository.findById(saleId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Ticket sale not found with id: " + saleId));

        if (sale.getStatus() != SaleStatus.COMPLETED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Only COMPLETED sales can be refunded. Current status: " + sale.getStatus());
        }

        BookingDTO booking;

        try {
            booking = bookingServiceClient.getBooking(sale.getBookingId());

        } catch (FeignException.NotFound e) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Booking not found"
            );

        } catch (FeignException e) {

            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "booking-service unavailable"
            );
        }

        if (booking.getEventId() == null) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "booking has no associated event"
            );
        }

        EventDTO event;

        try {
            event = eventServiceClient.getEvent(booking.getEventId());

        } catch (FeignException.NotFound e) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Event not found"
            );

        } catch (FeignException e) {

            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "event-service unavailable"
            );
        }

        LocalDateTime eventDate = event.getEventDate();

        if (eventDate == null) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "event has no eventDate"
            );
        }

        long hoursUntilEvent = Duration.between(LocalDateTime.now(), eventDate).toHours();

        RefundStrategySelector selector = new RefundStrategySelector();
        RefundStrategy strategy = selector.select(sale, eventDate);

        RefundRequest innerRequest = new RefundRequest();
        innerRequest.setReason(request.getReason());

        RefundResult result = strategy.calculateRefund(sale, innerRequest, eventDate);
        String strategyName = result.getStrategyName();

        if (strategyName.equals("NoRefundStrategy")) {

            Map<String, Object> deniedPayload = new HashMap<>();
            deniedPayload.put("saleId", saleId);
            deniedPayload.put("strategyName", "NoRefundStrategy");
            deniedPayload.put("reason", "refund window expired");
            deniedPayload.put("hoursUntilEvent", hoursUntilEvent);
            deniedPayload.put("method", sale.getMethod() != null ? sale.getMethod().name() : null);
            deniedPayload.put("amount", sale.getAmount());
            notifyObservers("REFUND_DENIED", deniedPayload);

            cacheUtils.evictByPattern("sales-service::S5-F10::*");
            cacheUtils.evictByPattern("sales-service::S5-F11::" + saleId);

            return RefundWindowResult.denied("refund window expired");
        }

        double refundAmount = result.getAmount();

        sale.setStatus(SaleStatus.REFUNDED);

        Map<String, Object> details = sale.getTransactionDetails();
        if (details == null) details = new HashMap<>();
        details.put("refundAmount", refundAmount);
        details.put("refundPolicy", strategyName);
        details.put("refundReason", request.getReason());
        details.put("refundedAt", LocalDateTime.now().toString());
        sale.setTransactionDetails(details);

        TicketSale saved = ticketSaleRepository.save(sale);

        Map<String, Object> refundedPayload = new HashMap<>();
        refundedPayload.put("saleId", saleId);
        refundedPayload.put("strategyName", strategyName);
        refundedPayload.put("reason", request.getReason());
        refundedPayload.put("originalAmount", sale.getAmount());
        refundedPayload.put("refundAmount", refundAmount);
        refundedPayload.put("hoursUntilEvent", hoursUntilEvent);
        refundedPayload.put("method", saved.getMethod() != null ? saved.getMethod().name() : null);
        refundedPayload.put("amount", saved.getAmount());
        notifyObservers("REFUNDED", refundedPayload);

        cacheUtils.evictByPattern("sales-service::S5-F10::*");
        cacheUtils.evictByPattern("sales-service::S5-F11::" + saleId);
        cacheUtils.evict("sales-service::ticket-sale::" + saleId);

        return RefundWindowResult.success(saved);
    }

    public UserSaleSummaryDTO getUserSaleSummaryCached(Long userId) {
        String key = "sales-service::S5-F3::" + userId;
        UserSaleSummaryDTO result = getUserSaleSummary(userId);
        try { cacheUtils.put(key, "cached", 600); } catch (Exception ignored) {}
        return result;
    }

    public RevenueReportDTO getRevenueReportCached(LocalDate startDate, LocalDate endDate) {
        String key = "sales-service::S5-F6::" + startDate + "::" + endDate;
        RevenueReportDTO result = getRevenueReport(startDate, endDate);
        try { cacheUtils.put(key, "cached", 600); } catch (Exception ignored) {}
        return result;
    }

    public BigDecimal getUserSalesTotal(Long userId, String startDate, String endDate) {
        LocalDateTime start = LocalDate.parse(startDate).atStartOfDay();
        LocalDateTime end   = LocalDate.parse(endDate).atTime(23, 59, 59);
        BigDecimal total = ticketSaleRepository.getUserSalesTotal(userId, start, end);
        return total != null ? total : BigDecimal.ZERO;
    }
}
