package com.team23.eventticketing.booking.service;

import com.team23.eventticketing.booking.dto.BookingCostEstimateDTO;
import com.team23.eventticketing.booking.model.Booking;
import com.team23.eventticketing.booking.model.BookingStatus;
import com.team23.eventticketing.booking.repository.BookingRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
public class BookingService {

    private final BookingRepository bookingRepository;

    public BookingService(BookingRepository bookingRepository) {
        this.bookingRepository = bookingRepository;
    }

    @Transactional
    public Booking createBooking(Booking booking) {
        return bookingRepository.save(booking);
    }

    public Booking getBookingById(Long id) {
        return bookingRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Booking not found with id: " + id));
    }

    public List<Booking> getAllBookings() {
        return bookingRepository.findAll();
    }

    @Transactional
    public Booking updateBooking(Long id, Booking booking) {
        Booking existing = bookingRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Booking not found with id: " + id));

        if (booking.getUserId() != null) existing.setUserId(booking.getUserId());
        if (booking.getEventId() != null) existing.setEventId(booking.getEventId());
        if (booking.getContactEmail() != null) existing.setContactEmail(booking.getContactEmail());
        if (booking.getStatus() != null) existing.setStatus(booking.getStatus());
        if (booking.getTotalAmount() != null) existing.setTotalAmount(booking.getTotalAmount());
        if (booking.getMetadata() != null) existing.setMetadata(booking.getMetadata());
        if (booking.getConfirmedAt() != null) existing.setConfirmedAt(booking.getConfirmedAt());

        return bookingRepository.save(existing);
    }

    @Transactional
    public void deleteBooking(Long id) {
        bookingRepository.deleteById(id);
    }

    public List<Booking> searchByStatusAndDateRange(String status, LocalDateTime startDate, LocalDateTime endDate) {
        return bookingRepository.searchByStatusAndDateRange(status, startDate, endDate);
    }

    public BookingCostEstimateDTO getBookingCostEstimate(Long eventId, Integer ticketCount, String ticketTier) {
        Double avgCapacity = bookingRepository.findAverageSessionCapacityByEventId(eventId);
        if (avgCapacity == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No sessions found for event: " + eventId);
        }

        double basePrice = avgCapacity / 10.0;
        double tierMultiplier;

        if (ticketTier.equalsIgnoreCase("VIP")){
            tierMultiplier = 2.5;
        }
        else {
            tierMultiplier = 1.0;
        }

        double ticketCost = basePrice * tierMultiplier * ticketCount;
        double serviceFee = ticketCost * 0.15;

        Long activeCount = bookingRepository.countActiveBookingsByEventId(eventId);
        double demandMultiplier;
        if (activeCount > 200) {

            demandMultiplier = 1.5;

        } else if (activeCount > 50) {

            demandMultiplier = 1.25;
            
        } else {
            demandMultiplier = 1.0;
            
        }

        double estimatedTotal = (ticketCost + serviceFee) * demandMultiplier;

        return new BookingCostEstimateDTO(ticketCost, serviceFee, estimatedTotal, demandMultiplier);
    }

    @Transactional
    public Booking confirmBooking(Long bookingId, Long eventId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found with id: " + bookingId));

        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Can only confirm a PENDING booking");
        }

        List<Map<String, Object>> eventResults = bookingRepository.findEventByIdNative(eventId);
        if (eventResults.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found with id: " + eventId);
        }

        String eventStatus = eventResults.get(0).get("status").toString();
        if (!"UPCOMING".equals(eventStatus)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Event is not UPCOMING");
        }

        booking.setEventId(eventId);
        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setConfirmedAt(LocalDateTime.now());

        return bookingRepository.save(booking);
    }
}
