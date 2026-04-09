package com.team23.eventticketing.sales.service;

import com.team23.eventticketing.sales.model.SaleStatus;
import com.team23.eventticketing.sales.model.TicketSale;
import com.team23.eventticketing.sales.repository.TicketSaleRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashMap;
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
        if (!"FAILED".equals(sale.getStatus().name())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Only FAILED sales can be retried");
        }
        sale.setStatus(SaleStatus.COMPLETED);
        Map<String, Object> details = sale.getTransactionDetails();
        if (details == null) {
            details = new HashMap<>();
        }

        int retryAttempt = 0;
        if (details.get("retryAttempt") != null) {
            retryAttempt = (int) details.get("retryAttempt");
        }
        details.put("retryAttempt", retryAttempt + 1);

        details.put("gatewayResponse", "approved");

        sale.setTransactionDetails(details);

        return ticketSaleRepository.save(sale);
    }
}
