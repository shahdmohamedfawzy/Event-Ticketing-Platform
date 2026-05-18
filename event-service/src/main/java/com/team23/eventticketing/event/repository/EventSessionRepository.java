package com.team23.eventticketing.event.repository;

import com.team23.eventticketing.event.model.EventSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface EventSessionRepository extends JpaRepository<EventSession, Long> {

    List<EventSession> findByEventId(Long eventId);

    List<EventSession> findByEventIdAndVerifiedFalse(Long eventId);

    @Modifying
    @Transactional
    @Query(value = "INSERT INTO event_sessions (title, speaker, start_time, end_time, capacity, verified, metadata, created_at, event_id) " +
            "VALUES (:title, :speaker, :startTime, :endTime, :capacity, :verified, CAST(:metadata AS jsonb), :createdAt, :eventId)",
            nativeQuery = true)
    void saveSessionWithJsonb(@Param("title") String title,
                              @Param("speaker") String speaker,
                              @Param("startTime") LocalDateTime startTime,
                              @Param("endTime") LocalDateTime endTime,
                              @Param("capacity") Integer capacity,
                              @Param("verified") Boolean verified,
                              @Param("metadata") String metadata,
                              @Param("createdAt") LocalDateTime createdAt,
                              @Param("eventId") Long eventId);

    @Modifying(clearAutomatically = true)
    @Transactional
    @Query(value = "UPDATE event_sessions SET title = :title, speaker = :speaker, start_time = :startTime, " +
            "end_time = :endTime, capacity = :capacity, verified = :verified, metadata = CAST(:metadata AS jsonb) " +
            "WHERE id = :id",
            nativeQuery = true)
    void updateSessionWithJsonb(@Param("id") Long id,
                                @Param("title") String title,
                                @Param("speaker") String speaker,
                                @Param("startTime") LocalDateTime startTime,
                                @Param("endTime") LocalDateTime endTime,
                                @Param("capacity") Integer capacity,
                                @Param("verified") Boolean verified,
                                @Param("metadata") String metadata);

    @Modifying(clearAutomatically = true, flushAutomatically = false)
    @Query(value = "UPDATE event_sessions SET verified = :verified, metadata = CAST(:metadata AS jsonb) WHERE id = :id",
            nativeQuery = true)
    void updateVerification(@Param("id") Long id,
                            @Param("verified") Boolean verified,
                            @Param("metadata") String metadata);

    @Query("SELECT DISTINCT es.event.id FROM EventSession es WHERE es.verified = false")
    List<Long> findEventIdsWithUnverifiedSessions();

    @Query("SELECT COALESCE(AVG(es.capacity), 0.0) FROM EventSession es WHERE es.event.id = :eventId")
    Double findAvgCapacityByEventId(@Param("eventId") Long eventId);
}