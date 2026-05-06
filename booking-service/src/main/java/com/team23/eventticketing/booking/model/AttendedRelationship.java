package com.team23.eventticketing.booking.model;

import org.springframework.data.neo4j.core.schema.GeneratedValue;
import org.springframework.data.neo4j.core.schema.Id;
import org.springframework.data.neo4j.core.schema.Property;
import org.springframework.data.neo4j.core.schema.RelationshipProperties;
import org.springframework.data.neo4j.core.schema.TargetNode;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@RelationshipProperties
public class AttendedRelationship {

    @Id
    @GeneratedValue
    private Long id;

    private Integer attendanceCount = 0;

    private LocalDateTime lastAttendedDate;

    @Property("recorded_booking_ids")
    private List<Long> recordedBookingIds = new ArrayList<>();

    @TargetNode
    private EventNode event;

    public AttendedRelationship() {
    }

    public AttendedRelationship(EventNode event) {
        this.event = event;
        this.attendanceCount = 0;
        this.recordedBookingIds = new ArrayList<>();
    }

    public AttendedRelationship(
            EventNode event,
            Integer attendanceCount,
            LocalDateTime lastAttendedDate,
            List<Long> recordedBookingIds
    ) {
        this.event = event;
        this.attendanceCount = attendanceCount;
        this.lastAttendedDate = lastAttendedDate;
        this.recordedBookingIds = recordedBookingIds == null ? new ArrayList<>() : recordedBookingIds;
    }

    public Long getId() {
        return id;
    }

    public AttendedRelationship setId(Long id) {
        this.id = id;
        return this;
    }

    public Integer getAttendanceCount() {
        return attendanceCount;
    }

    public AttendedRelationship setAttendanceCount(Integer attendanceCount) {
        this.attendanceCount = attendanceCount;
        return this;
    }

    public LocalDateTime getLastAttendedDate() {
        return lastAttendedDate;
    }

    public AttendedRelationship setLastAttendedDate(LocalDateTime lastAttendedDate) {
        this.lastAttendedDate = lastAttendedDate;
        return this;
    }

    public List<Long> getRecordedBookingIds() {
        return recordedBookingIds;
    }

    public AttendedRelationship setRecordedBookingIds(List<Long> recordedBookingIds) {
        this.recordedBookingIds = recordedBookingIds == null ? new ArrayList<>() : recordedBookingIds;
        return this;
    }

    public EventNode getEvent() {
        return event;
    }

    public AttendedRelationship setEvent(EventNode event) {
        this.event = event;
        return this;
    }

    public boolean alreadyRecorded(Long bookingId) {
        return bookingId != null && recordedBookingIds != null && recordedBookingIds.contains(bookingId);
    }

    public void recordAttendance(Long bookingId, LocalDateTime attendedAt) {
        if (recordedBookingIds == null) {
            recordedBookingIds = new ArrayList<>();
        }

        if (bookingId != null && recordedBookingIds.contains(bookingId)) {
            return;
        }

        if (bookingId != null) {
            recordedBookingIds.add(bookingId);
        }

        attendanceCount = attendanceCount == null ? 1 : attendanceCount + 1;
        lastAttendedDate = attendedAt == null ? LocalDateTime.now() : attendedAt;
    }
}