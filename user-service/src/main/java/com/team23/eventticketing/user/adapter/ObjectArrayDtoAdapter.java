package com.team23.eventticketing.user.adapter;

import com.team23.eventticketing.user.dto.UserBookingSummaryDTO;
import org.springframework.stereotype.Component;

@Component
public class ObjectArrayDtoAdapter {

    public UserBookingSummaryDTO adapt(Object[] row) {
        return UserBookingSummaryDTO.builder()
                .userId(((Number) row[0]).longValue())
                .name((String) row[1])
                .totalBookings(((Number) row[2]).intValue())
                .completedBookings(((Number) row[3]).intValue())
                .cancelledBookings(((Number) row[4]).intValue())
                .totalSpent(((Number) row[5]).doubleValue())
                .averageBookingAmount(((Number) row[6]).doubleValue())
                .build();
    }
}