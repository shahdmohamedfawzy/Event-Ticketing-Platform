package com.team23.eventticketing.ticket.adapter;

import com.team23.eventticketing.ticket.dto.NearbyTicketDTO;
import org.springframework.stereotype.Component;

@Component
public class ObjectArrayDtoAdapter implements RecordAdapter<Object[], NearbyTicketDTO> {

    @Override
    public NearbyTicketDTO adapt(Object[] row) {
        return NearbyTicketDTO.builder()
                .ticketId(((Number) row[0]).longValue())
                .attendeeName((String) row[1])
                .bookingId(((Number) row[2]).longValue())
                .eventName((String) row[3])
                .eventLat(row[4] != null ? ((Number) row[4]).doubleValue() : null)
                .eventLon(row[5] != null ? ((Number) row[5]).doubleValue() : null)
                .distanceKm(row[6] != null ? ((Number) row[6]).doubleValue() : null)
                .build();
    }
}