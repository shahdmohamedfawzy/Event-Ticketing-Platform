package com.team23.eventticketing.event.adapter;

import com.team23.eventticketing.event.dto.EventRevenueDTO;
import com.team23.eventticketing.event.dto.TopEventDTO;
import com.team23.eventticketing.event.model.Event;
import org.springframework.stereotype.Component;

@Component
public class ObjectArrayDtoAdapter {

    // Adapter for S2-F3: Event Revenue Summary
    public EventRevenueDTO adaptRevenue(Object[] result, Event event) {

        Object[] row;
        // Handle variations in how Hibernate returns single-row native queries
        if (result[0] instanceof Object[]) {
            row = (Object[]) result[0];
        } else {
            row = result;
        }

        return EventRevenueDTO.builder()
                .eventId(event.getId())
                .name(event.getName())
                .totalBookings(((Number) row[0]).intValue())
                .totalRevenue(((Number) row[1]).doubleValue())
                .averageBookingAmount(((Number) row[2]).doubleValue())
                .build();
    }

    // Adapter for S2-F6: Top Rated Events
    public TopEventDTO adaptTopEvent(Object[] row) {
        return TopEventDTO.builder()
                .eventId(((Number) row[0]).longValue())
                .name((String) row[1])
                .rating(((Number) row[2]).doubleValue())
                .totalBookings(((Number) row[3]).longValue())
                .build();
    }
}