package com.team23.eventticketing.booking.adapter;

import com.team23.eventticketing.booking.dto.BookingAnalyticsDTO;
import org.springframework.stereotype.Component;

/**
 * Adapter (DP-7, §3.8) for converting native-SQL {@code Object[]} projection
 * rows produced by {@code BookingRepository.getAnalyticsData} into a
 * {@link BookingAnalyticsDTO}. Required by §3.8 conditional retrofit:
 * "If your M1 feature uses Object[] ... wrap the mapping in an
 * ObjectArrayDtoAdapter class rather than doing inline mapping in the
 * service." S3-F6 (Get Booking Analytics) is the in-scope feature.
 */
@Component
public class BookingAnalyticsObjectArrayAdapter {

    public BookingAnalyticsDTO adapt(Object[] row) {
        if (row == null) return null;

        long total = ((Number) row[0]).longValue();
        long completed = ((Number) row[1]).longValue();
        long cancelled = ((Number) row[2]).longValue();
        double revenue = ((Number) row[3]).doubleValue();

        double avg = completed > 0 ? revenue / completed : 0.0;
        double rate = total > 0 ? (completed * 100.0) / total : 0.0;

        return BookingAnalyticsDTO.builder()
                .totalBookings(total)
                .completedBookings(completed)
                .cancelledBookings(cancelled)
                .totalRevenue(revenue)
                .averageBookingAmount(avg)
                .completionRate(rate)
                .build();
    }
}
