package com.team23.eventticketing.booking.service;

import com.team23.eventticketing.booking.model.Booking;
import com.team23.eventticketing.booking.repository.BookingRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.team23.eventticketing.booking.dto.BookingAnalyticsDTO;
import java.time.LocalDateTime;
import java.util.List;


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

        existing.setUserId(booking.getUserId());
        existing.setEventId(booking.getEventId());
        existing.setContactEmail(booking.getContactEmail());
        existing.setStatus(booking.getStatus());
        existing.setTotalAmount(booking.getTotalAmount());
        existing.setMetadata(booking.getMetadata());
        existing.setConfirmedAt(booking.getConfirmedAt());

        return bookingRepository.save(existing);
    }

    @Transactional
    public void deleteBooking(Long id) {
        bookingRepository.deleteById(id);
    }

    public BookingAnalyticsDTO getAnalytics(LocalDateTime startDate, LocalDateTime endDate) {
        List<Object[]> results = bookingRepository.getAnalyticsData(startDate, endDate);
        Object[] row = results.get(0);

        long total = ((Number) row[0]).longValue();
        long completed = ((Number) row[1]).longValue();
        long cancelled = ((Number) row[2]).longValue();
        double revenue = ((Number) row[3]).doubleValue();

        double avg = completed > 0 ? revenue / completed : 0;
        double rate = total > 0 ? (completed * 100.0) / total : 0;

        return new BookingAnalyticsDTO(total, completed, cancelled, revenue, avg, rate);
    }
}
