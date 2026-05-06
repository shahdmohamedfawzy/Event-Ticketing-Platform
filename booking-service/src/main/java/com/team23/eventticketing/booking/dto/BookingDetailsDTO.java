package com.team23.eventticketing.booking.dto;

import java.util.List;
import java.util.Map;

public class BookingDetailsDTO {
    private Long bookingId;
    private Long userId;
    private Long eventId;
    private String status;
    private Double totalAmount;
    private Map<String, Object> metadata;
    private List<BookingItemDTO> items;
    private int totalItems;
    private long confirmedItems;

    private BookingDetailsDTO() {}

    public Long getBookingId() { return bookingId; }
    public Long getUserId() { return userId; }
    public Long getEventId() { return eventId; }
    public String getStatus() { return status; }
    public Double getTotalAmount() { return totalAmount; }
    public Map<String, Object> getMetadata() { return metadata; }
    public List<BookingItemDTO> getItems() { return items; }
    public int getTotalItems() { return totalItems; }
    public long getConfirmedItems() { return confirmedItems; }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private Long bookingId;
        private Long userId;
        private Long eventId;
        private String status;
        private Double totalAmount;
        private Map<String, Object> metadata;
        private List<BookingItemDTO> items;
        private int totalItems;
        private long confirmedItems;

        public Builder bookingId(Long v) { this.bookingId = v; return this; }
        public Builder userId(Long v) { this.userId = v; return this; }
        public Builder eventId(Long v) { this.eventId = v; return this; }
        public Builder status(String v) { this.status = v; return this; }
        public Builder totalAmount(Double v) { this.totalAmount = v; return this; }
        public Builder metadata(Map<String, Object> v) { this.metadata = v; return this; }
        public Builder items(List<BookingItemDTO> v) { this.items = v; return this; }
        public Builder totalItems(int v) { this.totalItems = v; return this; }
        public Builder confirmedItems(long v) { this.confirmedItems = v; return this; }

        public BookingDetailsDTO build() {
            BookingDetailsDTO dto = new BookingDetailsDTO();
            dto.bookingId = this.bookingId;
            dto.userId = this.userId;
            dto.eventId = this.eventId;
            dto.status = this.status;
            dto.totalAmount = this.totalAmount;
            dto.metadata = this.metadata;
            dto.items = this.items;
            dto.totalItems = this.totalItems;
            dto.confirmedItems = this.confirmedItems;
            return dto;
        }
    }
}
