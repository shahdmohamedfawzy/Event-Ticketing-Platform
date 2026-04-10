package com.team23.eventticketing.event.repository;

import com.team23.eventticketing.event.model.Event;
import com.team23.eventticketing.event.model.EventCategory;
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

     List<Event> findByCategory(EventCategory category);

  @Query("SELECT e FROM Event e WHERE " +
       "(:category IS NULL OR e.category = :category) AND " +
       "(cast(:startDate as java.time.LocalDateTime) IS NULL OR e.eventDate >= :startDate) AND " +
       "(cast(:endDate as java.time.LocalDateTime) IS NULL OR e.eventDate <= :endDate) " +
       "ORDER BY e.eventDate ASC")
List<Event> searchEvents(@Param("category") EventCategory category,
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

    // ADDED FOR S2-F6: Get top rated events with booking counts
    @Query(value = "SELECT e.id as eventId, e.name as name, e.rating as rating, " +
            "COALESCE(COUNT(b.id), 0) as totalBookings " +
            "FROM events e " +
            "LEFT JOIN bookings b ON b.event_id = e.id AND b.status = 'COMPLETED' " +
            "GROUP BY e.id, e.name, e.rating " +
            "ORDER BY e.rating DESC " +
            "LIMIT :limit",
            nativeQuery = true)
    List<Object[]> findTopRatedEventsWithBookingCount(@Param("limit") int limit);
    // ADDED FOR S2-F5: Search events by JSONB details key-value pair and optional status
    @Query(value = "SELECT * FROM events e WHERE " +
            "e.details->>:#{#key} = :value AND " +
            "(:status IS NULL OR e.status = cast(:status as varchar))",
            nativeQuery = true)
    List<Event> searchByDetailsKeyValueAndStatus(@Param("key") String key,
                                                 @Param("value") String value,
                                                 @Param("status") String status);
    // ADDED FOR S2-F4: Check for active bookings before cancelling event
    @Query(value = "SELECT COUNT(*) FROM bookings b WHERE b.event_id = :eventId AND b.status IN ('PENDING', 'CONFIRMED', 'CHECKED_IN')", nativeQuery = true)
    long countActiveBookingsByEventId(@Param("eventId") Long eventId);

    // ADDED FOR S2-F4: Update only the status (to avoid JSONB issues)
    @Modifying
    @Transactional
    @Query(value = "UPDATE events SET status = cast(:status as varchar) WHERE id = :id", nativeQuery = true)
    void updateStatusOnly(@Param("id") Long id, @Param("status") String status);
    @Query(value = "SELECT COUNT(b.id), COALESCE(SUM(b.total_amount), 0), COALESCE(AVG(b.total_amount), 0) " +
            "FROM bookings b " +
            "WHERE b.event_id = :eventId " +
            "AND b.status = 'COMPLETED' " +
            "AND b.booking_date >= :startDate " +
            "AND b.booking_date <= :endDate",
            nativeQuery = true)
    Object[] getRevenueSummary(@Param("eventId") Long eventId,
                               @Param("startDate") LocalDateTime startDate,
                               @Param("endDate") LocalDateTime endDate);

    @Query(value = "SELECT b.event_id, b.status, b.total_amount, b.booking_date FROM bookings b WHERE b.event_id = :eventId",
            nativeQuery = true)
    List<Object[]> debugBookings(@Param("eventId") Long eventId);

    @Query("SELECT DISTINCT e FROM Event e JOIN e.eventSessions s WHERE s.verified = false")
    List<Event> findEventsWithUnverifiedSessions();

    @Modifying
    @Transactional
    @Query(value = "UPDATE events SET rating = :rating, total_ratings = :totalRatings WHERE id = :id",
            nativeQuery = true)
    void updateRating(@Param("id") Long id,
                      @Param("rating") Double rating,
                      @Param("totalRatings") Integer totalRatings);
}