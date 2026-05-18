package com.team23.eventticketing.sales.controller;

import com.team23.eventticketing.sales.dto.*;
import com.team23.eventticketing.sales.model.SaleStatus;
import com.team23.eventticketing.sales.model.TicketSale;
import com.team23.eventticketing.sales.service.TicketSaleService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.team23.eventticketing.sales.service.SaleAuditTrailService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/sales")
public class TicketSaleController {

    private final TicketSaleService ticketSaleService;
    private final SaleAuditTrailService saleAuditTrailService;

    public TicketSaleController(TicketSaleService ticketSaleService,
                                SaleAuditTrailService saleAuditTrailService) {
        this.ticketSaleService = ticketSaleService;
        this.saleAuditTrailService = saleAuditTrailService;
    }
    @PostMapping
    public ResponseEntity<TicketSale> create(@RequestBody TicketSale ticketSale) {
        TicketSale created = ticketSaleService.create(ticketSale);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/{id}")
    public ResponseEntity<TicketSale> getById(@PathVariable Long id) {
        TicketSale ticketSale = ticketSaleService.getById(id);
        return ResponseEntity.ok(ticketSale);
    }

    @GetMapping
    public ResponseEntity<List<TicketSale>> getAll() {
        List<TicketSale> ticketSales = ticketSaleService.getAll();
        return ResponseEntity.ok(ticketSales);
    }

    @PutMapping("/{id}")
    public ResponseEntity<TicketSale> update(@PathVariable Long id, @RequestBody TicketSale ticketSale) {
        TicketSale updated = ticketSaleService.update(id, ticketSale);
        return ResponseEntity.ok(updated);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        ticketSaleService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{saleId}/details")
    public ResponseEntity<SaleDetailsDTO> getSaleDetails(@PathVariable Long saleId) {
        return ResponseEntity.ok(ticketSaleService.getSaleDetails(saleId));
    }

    @PostMapping("/booking/{bookingId}")
    public ResponseEntity<TicketSale> processPayment(
            @PathVariable Long bookingId,
            @RequestBody ProcessPaymentRequest request,
            @RequestParam(defaultValue = "false") boolean simulateFailure) {
        TicketSale sale = ticketSaleService.processPayment(bookingId, request, simulateFailure);
        return ResponseEntity.status(HttpStatus.CREATED).body(sale);
    }

    @PutMapping("/{id}/retry")
    public ResponseEntity<TicketSale> retry(@PathVariable Long id) {
        TicketSale result = ticketSaleService.retryFailedSale(id);
        return ResponseEntity.ok(result);
    }

    @GetMapping("/search")
    public ResponseEntity<List<TicketSale>> filterSales(
            @RequestParam(required = false) SaleStatus status,
            @RequestParam LocalDate startDate,
            @RequestParam LocalDate endDate) {
        if (startDate.isAfter(endDate)) {
            throw new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.BAD_REQUEST, "startDate must not be after endDate");
        }
        LocalDateTime start = startDate.atStartOfDay();
        LocalDateTime end = endDate.atTime(23, 59, 59);
        List<TicketSale> result = ticketSaleService.search(status, start, end);
        return ResponseEntity.ok(result);
    }

    @GetMapping("/reports/revenue")
    public ResponseEntity<RevenueReportDTO> getRevenueReport(@RequestParam LocalDate startDate,
                                                             @RequestParam LocalDate endDate) {
        RevenueReportDTO report = ticketSaleService.getRevenueReportCached(startDate, endDate);
        return ResponseEntity.ok(report);
    }

    @GetMapping("/user/{userId}/summary")
    public ResponseEntity<UserSaleSummaryDTO> getUserSaleSummary(@PathVariable Long userId) {
        UserSaleSummaryDTO summary = ticketSaleService.getUserSaleSummaryCached(userId);
        return ResponseEntity.ok(summary);
    }

    @PutMapping("/{id}/refund")
    public ResponseEntity<TicketSale> refundSale(
            @PathVariable Long id,
            @RequestBody Map<String, String> body) {
        String reason = body.get("reason");
        TicketSale updated = ticketSaleService.refundSale(id, reason);
        return ResponseEntity.ok(updated);
    }

    @PostMapping("/{id}/refund-window-policy")
    public ResponseEntity<?> processRefundWithWindowPolicy(
            @PathVariable Long id,
            @RequestBody RefundWindowRequest request) {
        RefundWindowResult result = ticketSaleService.processRefundWithWindowPolicy(id, request);
        if (result.isDenied()) {
            return ResponseEntity
                    .status(HttpStatus.BAD_REQUEST)
                    .body(Map.of(
                            "error", result.getDenialReason(),
                            "strategy", "NoRefundStrategy"
                    ));
        }
        return ResponseEntity.ok(result.getTicketSale());
    }

    @GetMapping("/{id}/audit-trail")
    public ResponseEntity<?> getAuditTrail(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(saleAuditTrailService.getAuditTrail(id));
        } catch (org.springframework.web.server.ResponseStatusException e) {
            return ResponseEntity.status(e.getStatusCode())
                    .body("{\"error\": \"" + e.getReason() + "\"}");
        }
    }

    @GetMapping("/user/{userId}/total")
    public ResponseEntity<BigDecimal> getUserTotal(
            @PathVariable Long userId,
            @RequestParam String startDate,
            @RequestParam String endDate) {
        BigDecimal total = ticketSaleService.getUserSalesTotal(userId, startDate, endDate);
        return ResponseEntity.ok(total);
    }
}
