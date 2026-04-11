package com.team23.eventticketing.booking.service;

import com.team23.eventticketing.booking.dto.BookingItemRequest;
import com.team23.eventticketing.booking.model.Booking;
import com.team23.eventticketing.booking.model.BookingItem;
import com.team23.eventticketing.booking.model.BookingItemStatus;
import com.team23.eventticketing.booking.repository.BookingItemRepository;
import com.team23.eventticketing.booking.repository.BookingRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class BookingItemService {

    private final BookingItemRepository bookingItemRepository;
    private final BookingRepository bookingRepository;

    public BookingItemService(BookingItemRepository bookingItemRepository,
                              BookingRepository bookingRepository) {
        this.bookingItemRepository = bookingItemRepository;
        this.bookingRepository = bookingRepository;
    }

    @Transactional
    public BookingItem createBookingItem(BookingItemRequest req) {
        if (req.getBookingId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "bookingId is required");
        }
        Booking booking = bookingRepository.findById(req.getBookingId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Booking not found with id: " + req.getBookingId()));

        BookingItem item = new BookingItem();
        item.setBooking(booking);
        item.setSessionId(req.getSessionId());
        item.setSessionTitle(req.getSessionTitle());
        item.setQuantity(req.getQuantity());
        item.setUnitPrice(req.getUnitPrice());
        item.setStatus(BookingItemStatus.RESERVED);
        item.setMetadata(req.getMetadata());

        int maxOrder = bookingItemRepository.findMaxEventOrder(booking.getId());
        item.setEventOrder(maxOrder + 1);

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

        if (item.getEventOrder() != null) existing.setEventOrder(item.getEventOrder());
        if (item.getSessionId() != null) existing.setSessionId(item.getSessionId());
        if (item.getSessionTitle() != null) existing.setSessionTitle(item.getSessionTitle());
        if (item.getQuantity() != null) existing.setQuantity(item.getQuantity());
        if (item.getUnitPrice() != null) existing.setUnitPrice(item.getUnitPrice());
        if (item.getStatus() != null) existing.setStatus(item.getStatus());
        if (item.getMetadata() != null) existing.setMetadata(item.getMetadata());

        return bookingItemRepository.save(existing);
    }

    @Transactional
    public void deleteBookingItem(Long id) {
        bookingItemRepository.deleteById(id);
    }
}
