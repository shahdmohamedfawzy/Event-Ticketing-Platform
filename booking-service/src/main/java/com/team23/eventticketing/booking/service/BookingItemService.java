package com.team23.eventticketing.booking.service;

import com.team23.eventticketing.booking.dto.BookingItemRequest;
import com.team23.eventticketing.booking.model.Booking;
import com.team23.eventticketing.booking.model.BookingItem;
import com.team23.eventticketing.booking.model.BookingItemStatus;
import com.team23.eventticketing.booking.config.CacheUtils;
import com.team23.eventticketing.booking.observer.EntityObserver;
import com.team23.eventticketing.booking.observer.MongoEventLogger;
import com.team23.eventticketing.booking.repository.BookingItemRepository;
import com.team23.eventticketing.booking.repository.BookingRepository;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class BookingItemService {

    private final BookingItemRepository bookingItemRepository;
    private final BookingRepository bookingRepository;
    private final CacheUtils cacheUtils;
    private final List<EntityObserver> observers = new ArrayList<>();

    public BookingItemService(BookingItemRepository bookingItemRepository,
                              BookingRepository bookingRepository,
                              MongoEventLogger mongoEventLogger,
                              CacheUtils cacheUtils) {
        this.bookingItemRepository = bookingItemRepository;
        this.bookingRepository = bookingRepository;
        this.cacheUtils = cacheUtils;
        this.observers.add(mongoEventLogger);
    }

    public void register(EntityObserver observer) { observers.add(observer); }
    public void unregister(EntityObserver observer) { observers.remove(observer); }

    private void notifyObservers(String eventType, Object payload) {
        for (EntityObserver o : observers) o.onEvent(eventType, payload);
    }

    private void invalidateBookingItemCaches(Long itemId, Long bookingId, Long eventId) {
        if (itemId != null) cacheUtils.evict("booking-service::booking-item::" + itemId);
        cacheUtils.evictByPattern("booking-service::S3-F*::*");
        if (bookingId != null) cacheUtils.evict("booking-service::booking::" + bookingId);
        if (eventId != null) cacheUtils.evict("event-service::S2-F12::" + eventId);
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

        BookingItem saved = bookingItemRepository.save(item);

        Map<String, Object> payload = new HashMap<>();
        payload.put("bookingId", booking.getId());
        payload.put("itemId", saved.getId());
        notifyObservers("BOOKING_ITEM_CREATED", payload);
        invalidateBookingItemCaches(saved.getId(), booking.getId(), booking.getEventId());
        return saved;
    }

    @Cacheable(cacheNames = "booking-15min",
            key = "'booking-service::booking-item::' + #id")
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

        BookingItem saved = bookingItemRepository.save(existing);

        Long parentBookingId = saved.getBooking() != null ? saved.getBooking().getId() : null;
        Long parentEventId = saved.getBooking() != null ? saved.getBooking().getEventId() : null;

        Map<String, Object> payload = new HashMap<>();
        payload.put("bookingId", parentBookingId);
        payload.put("itemId", saved.getId());
        notifyObservers("BOOKING_ITEM_UPDATED", payload);
        invalidateBookingItemCaches(saved.getId(), parentBookingId, parentEventId);
        return saved;
    }

    @Transactional
    public void deleteBookingItem(Long id) {
        Optional<BookingItem> existing = bookingItemRepository.findById(id);
        bookingItemRepository.deleteById(id);
        if (existing.isPresent()) {
            BookingItem item = existing.get();
            Long parentBookingId = item.getBooking() != null ? item.getBooking().getId() : null;
            Long parentEventId = item.getBooking() != null ? item.getBooking().getEventId() : null;
            Map<String, Object> payload = new HashMap<>();
            payload.put("bookingId", parentBookingId);
            payload.put("itemId", id);
            notifyObservers("BOOKING_ITEM_DELETED", payload);
            invalidateBookingItemCaches(id, parentBookingId, parentEventId);
        }
    }
}
