package com.team23.eventticketing.sales.service;

import com.team23.eventticketing.sales.dto.RevenueReportDTO;
import com.team23.eventticketing.sales.dto.UserSaleSummaryDTO;
import com.team23.eventticketing.sales.model.SaleStatus;
import com.team23.eventticketing.sales.model.TicketSale;
import com.team23.eventticketing.sales.repository.TicketSaleRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class TicketSaleService {

    private final TicketSaleRepository ticketSaleRepository;

    public TicketSaleService(TicketSaleRepository ticketSaleRepository) {
        this.ticketSaleRepository = ticketSaleRepository;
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

    @Transactional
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
            return ticketSaleRepository.findByStatusAndCreatedAtBetween(status, start, end);
        }
        return ticketSaleRepository.findByCreatedAtBetween(start, end);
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
}