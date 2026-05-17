package com.team23.eventticketing.sales.service;

import com.team23.eventticketing.sales.dto.TierRevenueDTO;
import com.team23.eventticketing.sales.observer.PaymentAuditEvent;
import com.team23.eventticketing.sales.repository.PaymentAuditEventRepository;
import com.team23.eventticketing.sales.repository.TicketSaleRepository;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class TierAnalyticsService {

    private final TicketSaleRepository ticketSaleRepository;
    private final PaymentAuditEventRepository auditEventRepository;

    public TierAnalyticsService(TicketSaleRepository ticketSaleRepository,
                                PaymentAuditEventRepository auditEventRepository) {
        this.ticketSaleRepository = ticketSaleRepository;
        this.auditEventRepository = auditEventRepository;
    }

    public List<TierRevenueDTO> getTierRevenue(LocalDate startDate, LocalDate endDate) {

        // b) Validate date range
        if (startDate.isAfter(endDate)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "startDate must not be after endDate");
        }

        // f) Log ANALYTICS_VIEWED to MongoDB — always runs, even on cache hit
        java.util.Map<String, Object> auditPayload = new java.util.HashMap<>();
        auditPayload.put("action", "ANALYTICS_VIEWED");
        auditPayload.put("startDate", startDate.toString());
        auditPayload.put("endDate", endDate.toString());
        auditEventRepository.save(new PaymentAuditEvent(auditPayload));

        // fetch cached result
        return getCachedTierRevenue(startDate, endDate);
    }

    // g) Cache for 10 minutes — separated so audit log runs outside cache
    @Cacheable(value = "sales-service::S5-F10", key = "#startDate + '-' + #endDate")
    public List<TierRevenueDTO> getCachedTierRevenue(LocalDate startDate, LocalDate endDate) {

        // b) Expand to fully-closed datetime range
        LocalDateTime start = startDate.atStartOfDay();
        LocalDateTime end = endDate.atTime(23, 59, 59, 999000000);

        // c/d/e) Native SQL query
        List<Object[]> rows = ticketSaleRepository.findTierRevenue(start, end);

        // Map raw rows → DTOs
        return rows.stream().map(row -> {
            String tier        = (String) row[0];
            Double totalRev    = ((Number) row[1]).doubleValue();
            Long saleCount     = ((Number) row[2]).longValue();
            Long ticketsSold   = ((Number) row[3]).longValue();
            Double avgRevenue  = saleCount > 0 ? totalRev / saleCount : 0.0;

            return TierRevenueDTO.builder()
                    .tier(tier)
                    .totalRevenue(totalRev)
                    .saleCount(saleCount)
                    .ticketsSold(ticketsSold)
                    .averageRevenuePerSale(avgRevenue)
                    .build();
        }).toList();
    }
}