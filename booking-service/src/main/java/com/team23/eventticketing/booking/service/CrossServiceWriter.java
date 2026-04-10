package com.team23.eventticketing.booking.service;

import com.team23.eventticketing.booking.repository.BookingRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
public class CrossServiceWriter {

    private final BookingRepository bookingRepository;

    public CrossServiceWriter(BookingRepository bookingRepository) {
        this.bookingRepository = bookingRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void createPendingTicketSale(Long bookingId, Long userId, Double amount) {
        bookingRepository.createPendingTicketSale(bookingId, userId, amount);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void cancelValidTickets(Long bookingId) {
        bookingRepository.cancelValidTickets(bookingId);
    }
}
