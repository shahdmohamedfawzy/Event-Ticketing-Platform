package com.team23.eventticketing.event.repository;

import com.team23.eventticketing.event.observer.EventActivityEvent;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface EventActivityRepository extends MongoRepository<EventActivityEvent, String> {
    List<EventActivityEvent> findByEventIdOrderByTimestampDesc(Long eventId);
}
