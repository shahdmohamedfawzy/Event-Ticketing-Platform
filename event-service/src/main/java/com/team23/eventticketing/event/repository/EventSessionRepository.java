package com.team23.eventticketing.event.repository;

import com.team23.eventticketing.event.model.EventSession;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface EventSessionRepository extends JpaRepository<EventSession, Long> {
    List<EventSession> findByEventId(Long eventId);
    List<EventSession> findByEventIdAndVerifiedFalse(Long eventId);
}