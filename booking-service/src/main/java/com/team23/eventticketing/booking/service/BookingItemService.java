package com.team23.eventticketing.booking.service;

import com.team23.eventticketing.booking.model.BookingItem;
import com.team23.eventticketing.booking.repository.BookingItemRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class BookingItemService {

    private final BookingItemRepository bookingItemRepository;

    public BookingItemService(BookingItemRepository bookingItemRepository) {
        this.bookingItemRepository = bookingItemRepository;
    }

    @Transactional
    public BookingItem createBookingItem(BookingItem item) {
        return bookingItemRepository.save(item);
    }

    public BookingItem getBookingItemById(Long id) {
        return bookingItemRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "BookingItem not found with id: " + id));
    }

    public List<BookingItem> getAllBookingItems() {
        return bookingItemRepository.findAll();
    }

    @Transactional
    public BookingItem updateBookingItem(Long id, BookingItem item) {
        BookingItem existing = bookingItemRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "BookingItem not found with id: " + id));

        existing.setEventOrder(item.getEventOrder());
        existing.setSessionId(item.getSessionId());
        existing.setSessionTitle(item.getSessionTitle());
        existing.setQuantity(item.getQuantity());
        existing.setUnitPrice(item.getUnitPrice());
        existing.setStatus(item.getStatus());
        existing.setMetadata(item.getMetadata());

        return bookingItemRepository.save(existing);
    }

    @Transactional
    public void deleteBookingItem(Long id) {
        bookingItemRepository.deleteById(id);
    }
}
