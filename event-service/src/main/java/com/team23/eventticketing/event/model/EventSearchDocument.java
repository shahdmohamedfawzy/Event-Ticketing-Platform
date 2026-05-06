package com.team23.eventticketing.event.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.elasticsearch.annotations.DateFormat;
import org.springframework.data.elasticsearch.annotations.Document;
import org.springframework.data.elasticsearch.annotations.Field;
import org.springframework.data.elasticsearch.annotations.FieldType;

import java.time.LocalDateTime;

@Document(indexName = "events")
public class EventSearchDocument {

    @Id
    @Field(type = FieldType.Keyword)
    private Long id;

    @Field(type = FieldType.Text)
    private String name;

    @Field(type = FieldType.Keyword)
    private String category;

    @Field(type = FieldType.Text)
    private String venue;

    @Field(type = FieldType.Text)
    private String description;

    @Field(type = FieldType.Date, format = DateFormat.date_hour_minute_second)
    private LocalDateTime eventDate;

    @Field(type = FieldType.Double)
    private Double rating;

    @Field(type = FieldType.Keyword)
    private String status;

    public EventSearchDocument() {
    }

    public EventSearchDocument(
            Long id,
            String name,
            String category,
            String venue,
            String description,
            LocalDateTime eventDate,
            Double rating,
            String status
    ) {
        this.id = id;
        this.name = name;
        this.category = category;
        this.venue = venue;
        this.description = description;
        this.eventDate = eventDate;
        this.rating = rating;
        this.status = status;
    }

    public Long getId() {
        return id;
    }

    public EventSearchDocument setId(Long id) {
        this.id = id;
        return this;
    }

    public String getName() {
        return name;
    }

    public EventSearchDocument setName(String name) {
        this.name = name;
        return this;
    }

    public String getCategory() {
        return category;
    }

    public EventSearchDocument setCategory(String category) {
        this.category = category;
        return this;
    }

    public String getVenue() {
        return venue;
    }

    public EventSearchDocument setVenue(String venue) {
        this.venue = venue;
        return this;
    }

    public String getDescription() {
        return description;
    }

    public EventSearchDocument setDescription(String description) {
        this.description = description;
        return this;
    }

    public LocalDateTime getEventDate() {
        return eventDate;
    }

    public EventSearchDocument setEventDate(LocalDateTime eventDate) {
        this.eventDate = eventDate;
        return this;
    }

    public Double getRating() {
        return rating;
    }

    public EventSearchDocument setRating(Double rating) {
        this.rating = rating;
        return this;
    }

    public String getStatus() {
        return status;
    }

    public EventSearchDocument setStatus(String status) {
        this.status = status;
        return this;
    }
}