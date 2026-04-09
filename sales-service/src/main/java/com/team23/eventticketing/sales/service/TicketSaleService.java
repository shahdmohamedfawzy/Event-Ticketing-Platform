package com.team23.eventticketing.sales.service;

import com.team23.eventticketing.sales.dto.RevenueReportDTO;
import com.team23.eventticketing.sales.model.TicketSale;
import com.team23.eventticketing.sales.repository.TicketSaleRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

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

    public RevenueReportDTO getRevenueReport(LocalDate startDate, LocalDate endDate) {
        if (startDate.isAfter(endDate)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "startDate cannot be after endDate");
        }

        LocalDateTime startDateTime = startDate.atStartOfDay();
        LocalDateTime endDateTime = endDate.plusDays(1).atStartOfDay();

        Object[] result = (Object[]) ticketSaleRepository.getRevenueReportByDateRange(startDateTime, endDateTime);

        double totalRevenue = result[0] != null ? ((Number) result[0]).doubleValue() : 0.0;
        long totalTransactions = result[1] != null ? ((Number) result[1]).longValue() : 0L;
        double refundedAmount = result[2] != null ? ((Number) result[2]).doubleValue() : 0.0;
        long refundCount = result[3] != null ? ((Number) result[3]).longValue() : 0L;

        double averageSale = totalTransactions == 0 ? 0.0 : totalRevenue / totalTransactions;

        return new RevenueReportDTO(
                totalRevenue,
                totalTransactions,
                averageSale,
                refundedAmount,
                refundCount
        );
    }
}