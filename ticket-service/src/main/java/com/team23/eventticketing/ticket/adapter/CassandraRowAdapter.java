package com.team23.eventticketing.ticket.adapter;

import com.team23.eventticketing.ticket.dto.TicketScanDTO;
import com.team23.eventticketing.ticket.model.TicketScanEvent;
import org.springframework.stereotype.Component;

@Component
public class CassandraRowAdapter {

    public TicketScanDTO adapt(TicketScanEvent source) {
        TicketScanDTO dto = new TicketScanDTO();
        dto.setTimestamp(source.getKey().getTimestamp());
        dto.setScanType(source.getScanType());
        dto.setAttendeeName(source.getAttendeeName());
        dto.setGate(source.getGate());
        dto.setSection(source.getSection());
        dto.setSeatNumber(source.getSeatNumber());
        dto.setNotes(source.getNotes());
        return dto;
    }
}
