package com.team23.eventticketing.sales.service;

import com.team23.eventticketing.sales.config.CacheUtils;
import com.team23.eventticketing.sales.dto.*;
import com.team23.eventticketing.sales.model.SaleStatus;
import com.team23.eventticketing.sales.model.TicketSale;
import com.team23.eventticketing.sales.observer.EntityObserver;
import com.team23.eventticketing.sales.observer.MongoEventLogger;
import com.team23.eventticketing.sales.repository.TicketSaleRepository;
import com.team23.eventticketing.sales.strategy.RefundRequest;
import com.team23.eventticketing.sales.strategy.RefundResult;
import com.team23.eventticketing.sales.strategy.RefundStrategy;
import com.team23.eventticketing.sales.strategy.RefundStrategySelector;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class TicketSaleService {

    private final TicketSaleRepository ticketSaleRepository;
    private final CacheUtils cacheUtils;

    private final List<EntityObserver> observers = new ArrayList<>();

    public void register(EntityObserver observer) {
        observers.add(observer);
    }

    public void unregister(EntityObserver observer) {
        observers.remove(observer);
    }

    private void notifyObservers(String eventType, Object payload) {
        for (EntityObserver observer : observers) {
            observer.onEvent(eventType, payload);
        }
    }

    public TicketSaleService(TicketSaleRepository ticketSaleRepository,
                             CacheUtils cacheUtils,
                             MongoEventLogger mongoEventLogger) {
        this.ticketSaleRepository = ticketSaleRepository;
        this.cacheUtils = cacheUtils;
        register(mongoEventLogger);
    }

    @Transactional
    public TicketSale create(TicketSale ticketSale) {
        return ticketSaleRepository.save(ticketSale);
    }

    public TicketSale getById(Long id) {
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

        return ticketSaleRepository.save(existing);
    }

    @Transactional
    public void delete(Long id) {
        if (!ticketSaleRepository.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        ticketSaleRepository.deleteById(id);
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

        double finalAmount = sale.getAmount() - totalDiscount;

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
    public TicketSale processPayment(Long bookingId, ProcessPaymentRequest request) {

        if (bookingId == null || bookingId <= 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found");
        }

        if (request == null || request.getMethod() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Payment method required");
        }

        if (!ticketSaleRepository.existsBookingById(bookingId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found");
        }

        String bookingStatus = ticketSaleRepository.findBookingStatusByBookingId(bookingId);

        if (bookingStatus == null || !bookingStatus.trim().equalsIgnoreCase("COMPLETED")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Booking must be completed before payment");
        }

        TicketSale ticketSale = ticketSaleRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "TicketSale not found"));

        if (ticketSale.getStatus() == SaleStatus.COMPLETED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "already paid");
        }

        ticketSale.setMethod(request.getMethod());
        ticketSale.setStatus(SaleStatus.COMPLETED);
        ticketSale.setCreatedAt(LocalDateTime.now());

        Map<String, Object> details = new HashMap<>();

        if (request.getCardLastFour() != null && !request.getCardLastFour().isBlank()) {
            details.put("cardLastFour", request.getCardLastFour());
        }

        details.put("method", request.getMethod().name());
        details.put("paymentTime", LocalDateTime.now().toString());

        ticketSale.setTransactionDetails(details);

        return ticketSaleRepository.save(ticketSale);
    }

    public TicketSale retryFailedSale(Long id) {
        TicketSale sale = ticketSaleRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

        if (!SaleStatus.FAILED.equals(sale.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only FAILED sales can be retried");
        }

        sale.setStatus(SaleStatus.COMPLETED);
        Map<String, Object> details = sale.getTransactionDetails();
        if (details == null) {
            details = new HashMap<>();
        }

        int retryAttempt = 0;
        Object retryAttemptValue = details.get("retryAttempt");
        if (retryAttemptValue instanceof Number) {
            retryAttempt = ((Number) retryAttemptValue).intValue();
        }

        details.put("retryAttempt", retryAttempt + 1);
        details.put("gatewayResponse", "approved");
        sale.setTransactionDetails(details);

        return ticketSaleRepository.save(sale);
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
        if (details == null) {
            details = new HashMap<>();
        }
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

        Long eventId = ticketSaleRepository.findEventIdBySaleId(saleId);
        if (eventId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "booking has no associated event");
        }

        LocalDateTime eventDate = ticketSaleRepository.findEventDateBySaleId(saleId);
        if (eventDate == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "booking has no associated event");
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

}