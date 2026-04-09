package com.team23.eventticketing.event.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.team23.eventticketing.event.model.Event;
import com.team23.eventticketing.event.repository.EventRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.team23.eventticketing.event.dto.EventSessionAlertDTO;
import com.team23.eventticketing.event.model.EventSession;
import java.util.stream.Collectors;


import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class EventService {

    @Autowired
    private EventRepository eventRepository;


    private final ObjectMapper objectMapper = new ObjectMapper();

    private String toJson(Map<String, Object> map) {
        if (map == null) return null;
        try {
            return objectMapper.writeValueAsString(map);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Error converting map to JSON", e);
        }
    }

    public Event createEvent(Event event) {
        event.setCreatedAt(LocalDateTime.now());

        eventRepository.saveWithJsonb(
                event.getName(),
                event.getVenue(),
                event.getCategory().toString(),
                event.getStatus().toString(),
                event.getRating(),
                event.getTotalRatings(),
                event.getEventDate(),
                event.getCreatedAt(),
                toJson(event.getDetails())
        );

        List<Event> allEvents = eventRepository.findAll();
        if (!allEvents.isEmpty()) {
            return allEvents.get(allEvents.size() - 1);
        }
        return event;
    }

    public List<Event> getAllEvents() {
        return eventRepository.findAll();
    }

    public Optional<Event> getEventById(Long id) {
        return eventRepository.findById(id);
    }

    public Event updateEvent(Long id, Event eventDetails) {
        eventRepository.updateWithJsonb(
                id,
                eventDetails.getName(),
                eventDetails.getVenue(),
                eventDetails.getCategory().toString(),
                eventDetails.getStatus().toString(),
                eventDetails.getRating(),
                eventDetails.getTotalRatings(),
                eventDetails.getEventDate(),
                toJson(eventDetails.getDetails())
        );

        return eventRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Event not found with id: " + id));
    }

    public void deleteEvent(Long id) {
        Event event = eventRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Event not found with id: " + id));
        eventRepository.delete(event);
    }

    public List<EventSessionAlertDTO> getEventsWithUnverifiedSessions() {
        List<Event> events = eventRepository.findEventsWithUnverifiedSessions();

        return events.stream().map(event -> {
            List<EventSession> unverified = event.getEventSessions().stream()
                    .filter(s -> !Boolean.TRUE.equals(s.getVerified()))
                    .collect(Collectors.toList());

            return new EventSessionAlertDTO(
                    event.getId(),
                    event.getName(),
                    event.getStatus().toString(),
                    unverified
            );
        }).collect(Collectors.toList());
    }
}