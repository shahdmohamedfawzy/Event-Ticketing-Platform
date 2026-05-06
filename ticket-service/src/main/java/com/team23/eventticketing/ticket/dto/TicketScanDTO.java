package com.team23.eventticketing.ticket.dto;

import java.io.Serializable;
import java.time.Instant;

public class TicketScanDTO implements Serializable {

    private Instant timestamp;
    private String scanType;
    private String attendeeName;
    private String gate;
    private String section;
    private String seatNumber;
    private String notes;

    public TicketScanDTO() {}

    public Instant getTimestamp() { return timestamp; }
    public void setTimestamp(Instant timestamp) { this.timestamp = timestamp; }

    public String getScanType() { return scanType; }
    public void setScanType(String scanType) { this.scanType = scanType; }

    public String getAttendeeName() { return attendeeName; }
    public void setAttendeeName(String attendeeName) { this.attendeeName = attendeeName; }

    public String getGate() { return gate; }
    public void setGate(String gate) { this.gate = gate; }

    public String getSection() { return section; }
    public void setSection(String section) { this.section = section; }

    public String getSeatNumber() { return seatNumber; }
    public void setSeatNumber(String seatNumber) { this.seatNumber = seatNumber; }

    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
}