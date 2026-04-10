package com.team23.eventticketing.event.repository;

import com.team23.eventticketing.event.model.Event;
import com.team23.eventticketing.event.model.EventStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.List;

public interface EventRepository extends JpaRepository<Event, Long> {

    List<Event> findByStatus(EventStatus status);

    List<Event> findByCategory(String category);

    @Query("SELECT e FROM Event e WHERE " +
            "(:category IS NULL OR e.category = :category) AND " +
            "(:startDate IS NULL OR e.eventDate >= :startDate) AND " +
            "(:endDate IS NULL OR e.eventDate <= :endDate) " +
            "ORDER BY e.eventDate ASC")
    List<Event> searchEvents(@Param("category") String category,
                             @Param("startDate") LocalDateTime startDate,
                             @Param("endDate") LocalDateTime endDate);

    @Modifying
    @Transactional
    @Query(value = "INSERT INTO events (name, venue, category, status, rating, total_ratings, event_date, created_at, details) " +
            "VALUES (:name, :venue, cast(:category as varchar), cast(:status as varchar), :rating, :totalRatings, :eventDate, :createdAt, cast(:details as jsonb))",
            nativeQuery = true)
    void saveWithJsonb(@Param("name") String name,
                       @Param("venue") String venue,
                       @Param("category") String category,
                       @Param("status") String status,
                       @Param("rating") Double rating,
                       @Param("totalRatings") Integer totalRatings,
                       @Param("eventDate") LocalDateTime eventDate,
                       @Param("createdAt") LocalDateTime createdAt,
                       @Param("details") String details);

    @Modifying
    @Transactional
    @Query(value = "UPDATE events SET name = :name, venue = :venue, category = cast(:category as varchar), " +
            "status = cast(:status as varchar), rating = :rating, total_ratings = :totalRatings, " +
            "event_date = :eventDate, details = cast(:details as jsonb) WHERE id = :id",
            nativeQuery = true)
    void updateWithJsonb(@Param("id") Long id,
                         @Param("name") String name,
                         @Param("venue") String venue,
                         @Param("category") String category,
                         @Param("status") String status,
                         @Param("rating") Double rating,
                         @Param("totalRatings") Integer totalRatings,
                         @Param("eventDate") LocalDateTime eventDate,
                         @Param("details") String details);

    // ADDED FOR S2-F4: Check for active bookings before cancelling event
    @Query(value = "SELECT COUNT(*) FROM bookings b WHERE b.event_id = :eventId AND b.status IN ('PENDING', 'CONFIRMED', 'CHECKED_IN')", nativeQuery = true)
    long countActiveBookingsByEventId(@Param("eventId") Long eventId);

    // ADDED FOR S2-F4: Update only the status (to avoid JSONB issues)
    @Modifying
    @Transactional
    @Query(value = "UPDATE events SET status = cast(:status as varchar) WHERE id = :id", nativeQuery = true)
    void updateStatusOnly(@Param("id") Long id, @Param("status") String status);
}