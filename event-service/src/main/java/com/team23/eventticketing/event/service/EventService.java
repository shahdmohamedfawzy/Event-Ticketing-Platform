package com.team23.eventticketing.event.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.team23.eventticketing.event.dto.EventRevenueDTO;
import com.team23.eventticketing.event.model.Event;
import com.team23.eventticketing.event.repository.EventRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.rest.webmvc.ResourceNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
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

      //feature 3
  public EventRevenueDTO getEventRevenue(Long id, LocalDate startDate, LocalDate endDate) {
    Event event = eventRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Event not found with id: " + id));

    LocalDateTime start = startDate.atStartOfDay();
    LocalDateTime end = endDate.atTime(LocalTime.MAX);

    System.out.println("=== REVENUE DEBUG ===");
    System.out.println("Event ID: " + id);
    System.out.println("Start: " + start);
    System.out.println("End: " + end);

    Object[] result = eventRepository.getRevenueSummary(id, start, end);

    //System.out.println("Result length: " + result.length);
    //for (int i = 0; i < result.length; i++) {
    //    System.out.println("result[" + i + "] = " + result[i] + " | type: " + (result[i] != null ? result[i].getClass().getName() : "null"));
    //}

    // Handle both cases — single row or array of rows
    Object[] row;
    if (result[0] instanceof Object[]) {
       // System.out.println("result is array of arrays");
        row = (Object[]) result[0];
    } else {
        //System.out.println("result is flat array");
        row = result;
    }

    Integer totalBookings = ((Number) row[0]).intValue();
    Double totalRevenue = ((Number) row[1]).doubleValue();
    Double averageBookingAmount = ((Number) row[2]).doubleValue();

    //System.out.println("totalBookings: " + totalBookings);
    //System.out.println("totalRevenue: " + totalRevenue);
    //System.out.println("averageBookingAmount: " + averageBookingAmount);
    //System.out.println("=== CHECKING BOOKINGS ===");
//List<Object[]> allBookings = eventRepository.debugBookings(id);
//for (Object[] b : allBookings) {
    //System.out.println("booking event_id=" + b[0] + " status=" + b[1] + " amount=" + b[2] + " date=" + b[3]);
//}
    //System.out.println("=== END DEBUG ===");

    return new EventRevenueDTO(
            event.getId(),
            event.getName(),
            totalBookings,
            totalRevenue,
            averageBookingAmount
    );
}

}