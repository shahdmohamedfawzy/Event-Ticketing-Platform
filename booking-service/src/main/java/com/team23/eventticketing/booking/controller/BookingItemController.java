package com.team23.eventticketing.booking.controller;

import com.team23.eventticketing.booking.dto.BookingItemRequest;
import com.team23.eventticketing.booking.model.BookingItem;
import com.team23.eventticketing.booking.service.BookingItemService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/bookings/items")
public class BookingItemController {

    private final BookingItemService bookingItemService;

    public BookingItemController(BookingItemService bookingItemService) {
        this.bookingItemService = bookingItemService;
    }

    @PostMapping
    public ResponseEntity<BookingItem> createBookingItem(@RequestBody BookingItemRequest request) {
        BookingItem created = bookingItemService.createBookingItem(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/{id}")
    public ResponseEntity<BookingItem> getBookingItemById(@PathVariable Long id) {
        BookingItem item = bookingItemService.getBookingItemById(id);
        return ResponseEntity.ok(item);
    }

    @GetMapping
    public ResponseEntity<List<BookingItem>> getAllBookingItems() {
        List<BookingItem> items = bookingItemService.getAllBookingItems();
        return ResponseEntity.ok(items);
    }

    @PutMapping("/{id}")
    public ResponseEntity<BookingItem> updateBookingItem(@PathVariable Long id, @RequestBody BookingItem item) {
        BookingItem updated = bookingItemService.updateBookingItem(id, item);
        return ResponseEntity.ok(updated);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteBookingItem(@PathVariable Long id) {
        bookingItemService.deleteBookingItem(id);
        return ResponseEntity.noContent().build();
    }
}
