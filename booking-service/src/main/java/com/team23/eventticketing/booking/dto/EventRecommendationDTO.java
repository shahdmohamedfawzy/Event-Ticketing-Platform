package com.team23.eventticketing.booking.dto;

import java.io.Serializable;
import java.time.LocalDateTime;

public class EventRecommendationDTO implements Serializable {

    private Long eventId;
    private String name;
    private String category;
    private LocalDateTime eventDate;
    private Long score;

    public EventRecommendationDTO() {
    }

    public EventRecommendationDTO(Long eventId, String name, String category, LocalDateTime eventDate, Long score) {
        this.eventId = eventId;
        this.name = name;
        this.category = category;
        this.eventDate = eventDate;
        this.score = score;
    }

    public Long getEventId() {
        return eventId;
    }

    public void setEventId(Long eventId) {
        this.eventId = eventId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public LocalDateTime getEventDate() {
        return eventDate;
    }

    public void setEventDate(LocalDateTime eventDate) {
        this.eventDate = eventDate;
    }

    public Long getScore() {
        return score;
    }

    public void setScore(Long score) {
        this.score = score;
    }
}
