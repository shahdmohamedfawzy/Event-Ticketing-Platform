package com.team23.eventticketing.sales.service;

import com.team23.eventticketing.sales.dto.ProcessPaymentRequest;
import com.team23.eventticketing.sales.model.SaleStatus;
import com.team23.eventticketing.sales.model.TicketSale;
import com.team23.eventticketing.sales.repository.TicketSaleRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class TicketSaleService {

    private final TicketSaleRepository ticketSaleRepository;

    public TicketSaleService(TicketSaleRepository ticketSaleRepository ) {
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
    public TicketSale processPayment(Long bookingId, ProcessPaymentRequest request) {

        if (bookingId <= 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found");
        }

        if (request.getMethod() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Payment method required");
        }

        String bookingStatus = ticketSaleRepository.findBookingStatusByBookingId(bookingId);

        if (bookingStatus == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found");
        }

        if (!bookingStatus.equals("COMPLETED")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Booking must be completed before payment");
        }

        // 1. Get TicketSale
        TicketSale ticketSale = ticketSaleRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "TicketSale not found"));


        // 3. Already paid check
        if (ticketSaleRepository.existsByBookingIdAndStatus(bookingId, SaleStatus.COMPLETED)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "already paid");
        }

        // 4. Update status
        ticketSale.setStatus(SaleStatus.PENDING);

        // 5. Set payment method
        ticketSale.setMethod(request.getMethod());

        // 6. JSONB
        Map<String, Object> details = new HashMap<>();

        if (request.getCardLastFour() != null) {
            details.put("cardLastFour", request.getCardLastFour());
        }

        details.put("method", request.getMethod().name());
        details.put("paymentTime", LocalDateTime.now().toString());

        ticketSale.setTransactionDetails(details);
        ticketSale.setStatus(SaleStatus.COMPLETED);
        return ticketSaleRepository.save(ticketSale);
    }
}
