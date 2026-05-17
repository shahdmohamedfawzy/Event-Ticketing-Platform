package com.team23.eventticketing.sales.service;

import com.team23.eventticketing.contracts.feign.BookingServiceClient;
import com.team23.eventticketing.sales.dto.TierRevenueDTO;
import com.team23.eventticketing.sales.observer.PaymentAuditEvent;
import com.team23.eventticketing.sales.repository.PaymentAuditEventRepository;
import com.team23.eventticketing.sales.model.AuditEvent;
import com.team23.eventticketing.sales.model.SaleStatus;
import com.team23.eventticketing.sales.model.TicketSale;
import com.team23.eventticketing.sales.repository.AuditEventRepository;
import com.team23.eventticketing.sales.repository.TicketSaleRepository;
import feign.FeignException;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class TierAnalyticsService {

    private final TicketSaleRepository ticketSaleRepository;
    private final AuditEventRepository auditEventRepository;
    private final BookingServiceClient bookingServiceClient;
    private final PaymentAuditEventRepository audittEventRepository;

    public TierAnalyticsService(TicketSaleRepository ticketSaleRepository,
                                AuditEventRepository auditEventRepository,
                                BookingServiceClient bookingServiceClient) {
                                PaymentAuditEventRepository audittEventRepository) {
        this.ticketSaleRepository = ticketSaleRepository;
        this.auditEventRepository = auditEventRepository;
            this.audittEventRepository = audittEventRepository;

            this.bookingServiceClient = bookingServiceClient;
    }

    public List<TierRevenueDTO> getTierRevenue(LocalDate startDate, LocalDate endDate) {
        if (startDate.isAfter(endDate)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "startDate must not be after endDate"
            );
        }

        // f) Log ANALYTICS_VIEWED to MongoDB — always runs, even on cache hit
        java.util.Map<String, Object> auditPayload = new java.util.HashMap<>();
        auditPayload.put("action", "ANALYTICS_VIEWED");
        auditPayload.put("startDate", startDate.toString());
        auditPayload.put("endDate", endDate.toString());
        auditEventRepository.save(new PaymentAuditEvent(auditPayload));
        auditEventRepository.save(new AuditEvent(
                "ANALYTICS_VIEWED",
                "Tier analytics viewed for range: " + startDate + " to " + endDate
        ));

        // fetch cached result
        return getCachedTierRevenue(startDate, endDate);
    }

    @Cacheable(value = "sales-service::S5-F10", key = "T(java.util.Objects).hash(#startDate, #endDate)")
    // g) Cache for 10 minutes — separated so audit log runs outside cache
    @Cacheable(value = "sales-service::S5-F10", key = "#startDate + '-' + #endDate")
    public List<TierRevenueDTO> getCachedTierRevenue(LocalDate startDate, LocalDate endDate) {
        LocalDateTime start = startDate.atStartOfDay();
        LocalDateTime end = endDate.atTime(23, 59, 59, 999000000);

        List<TicketSale> sales = ticketSaleRepository
                .findByStatusAndCreatedAtBetweenOrderByCreatedAtDesc(
                        SaleStatus.PAID,
                        start,
                        end
                );

        Map<Long, List<Map<String, Object>>> bookingItemsCache = new HashMap<>();
        Map<String, TierAccumulator> grouped = new LinkedHashMap<>();

        for (TicketSale sale : sales) {
            Long bookingId = sale.getBookingId();
            if (bookingId == null) {
                continue;
            }

            List<Map<String, Object>> items = bookingItemsCache.computeIfAbsent(
                    bookingId,
                    id -> fetchBookingItemsSafely(id)
            );

            for (Map<String, Object> item : items) {
                String tier = extractTier(item);
                int quantity = extractInt(item.get("quantity"));
                double unitPrice = extractDouble(item.get("unitPrice"));

                if (quantity <= 0) {
                    quantity = 1;
                }

                TierAccumulator acc = grouped.computeIfAbsent(tier, k -> new TierAccumulator());
                acc.saleIds.add(sale.getId());
                acc.ticketsSold += quantity;
                acc.totalRevenue += unitPrice * quantity;
            }
        }

        return grouped.entrySet().stream()
                .map(entry -> {
                    TierAccumulator acc = entry.getValue();
                    long saleCount = acc.saleIds.size();
                    double averageRevenue = saleCount > 0
                            ? acc.totalRevenue / saleCount
                            : 0.0;

                    return TierRevenueDTO.builder()
                            .tier(entry.getKey())
                            .totalRevenue(acc.totalRevenue)
                            .saleCount(saleCount)
                            .ticketsSold(acc.ticketsSold)
                            .averageRevenuePerSale(averageRevenue)
                            .build();
                })
                .toList();
    }

    private List<Map<String, Object>> fetchBookingItemsSafely(Long bookingId) {
        try {
            return bookingServiceClient.getBookingItems(bookingId);
        } catch (FeignException.NotFound e) {
            return List.of();
        } catch (FeignException e) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "booking-service unavailable"
            );
        }
    }

    @SuppressWarnings("unchecked")
    private String extractTier(Map<String, Object> item) {
        Object metadataObj = item.get("metadata");

        if (metadataObj instanceof Map<?, ?> metadata) {
            Object tier = metadata.get("ticketTier");
            if (tier != null && !tier.toString().isBlank()) {
                return tier.toString();
            }
        }

        Object directTier = item.get("ticketTier");
        if (directTier != null && !directTier.toString().isBlank()) {
            return directTier.toString();
        }

        return "UNSPECIFIED";
    }

    private int extractInt(Object value) {
        if (value instanceof Number n) {
            return n.intValue();
        }
        if (value != null) {
            try {
                return Integer.parseInt(value.toString());
            } catch (NumberFormatException ignored) {
            }
        }
        return 0;
    }

    private double extractDouble(Object value) {
        if (value instanceof Number n) {
            return n.doubleValue();
        }
        if (value != null) {
            try {
                return Double.parseDouble(value.toString());
            } catch (NumberFormatException ignored) {
            }
        }
        return 0.0;
    }

    private static class TierAccumulator {
        private double totalRevenue = 0.0;
        private long ticketsSold = 0L;
        private final Set<Long> saleIds = new HashSet<>();
    }
}
