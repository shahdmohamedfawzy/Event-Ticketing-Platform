package com.team23.eventticketing.event.repository;

import com.team23.eventticketing.event.model.EventSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface EventSessionRepository extends JpaRepository<EventSession, Long> {

    List<EventSession> findByEventId(Long eventId);

    List<EventSession> findByEventIdAndVerifiedFalse(Long eventId);

    @Modifying(clearAutomatically = true, flushAutomatically = false)
    @Query(value = "UPDATE event_sessions SET verified = :verified, metadata = CAST(:metadata AS jsonb) WHERE id = :id",
            nativeQuery = true)
    void updateVerification(@Param("id") Long id,
                            @Param("verified") Boolean verified,
                            @Param("metadata") String metadata);
}