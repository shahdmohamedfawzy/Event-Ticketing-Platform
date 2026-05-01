package com.team23.eventticketing.booking.repository;

import com.team23.eventticketing.booking.model.UserNode;
import org.springframework.data.neo4j.repository.Neo4jRepository;
import org.springframework.data.neo4j.repository.query.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;

/**
 * Spring Data Neo4j repository for the User node and the ATTENDED relationship
 * upsert path used by S3-F11 (§10.3.2). The custom Cypher methods below host
 * the booking-service's recommendation graph mutations; the implicit
 * findById/save inherited from Neo4jRepository cover the basic User node
 * lookups.
 */
@Repository
public interface UserNodeRepository extends Neo4jRepository<UserNode, Long> {

    /**
     * §10.3.2 step d — idempotency check. Returns true if the given bookingId
     * has already been recorded against any ATTENDED relationship in the graph.
     * The marker lives in Neo4j (per spec §1: M2 must not alter any M1 PG schema).
     */
    @Query("MATCH ()-[r:ATTENDED]->() " +
            "WHERE $bookingId IN coalesce(r.recorded_booking_ids, []) " +
            "RETURN count(r) > 0")
    boolean isBookingRecorded(@Param("bookingId") Long bookingId);

    /**
     * §10.3.2 step g — atomic upsert of UserNode, EventNode, and the ATTENDED
     * relationship between them. On first create, sets attendanceCount=1; on
     * subsequent matches, increments the counter and appends the bookingId to
     * recorded_booking_ids. Caller MUST run isBookingRecorded() first and
     * short-circuit if true (per spec step d) — this method assumes the
     * bookingId is not yet recorded.
     */
    @Query("MERGE (u:User {userId: $userId}) " +
            "ON CREATE SET u.name = $userName " +
            "MERGE (e:Event {eventId: $eventId}) " +
            "ON CREATE SET e.name = $eventName, e.category = $eventCategory " +
            "MERGE (u)-[r:ATTENDED]->(e) " +
            "ON CREATE SET r.attendanceCount = 1, " +
            "              r.lastAttendedDate = $now, " +
            "              r.recorded_booking_ids = [$bookingId] " +
            "ON MATCH SET  r.attendanceCount = coalesce(r.attendanceCount, 0) + 1, " +
            "              r.lastAttendedDate = $now, " +
            "              r.recorded_booking_ids = coalesce(r.recorded_booking_ids, []) + $bookingId")
    void upsertAttendance(@Param("userId") Long userId,
                          @Param("userName") String userName,
                          @Param("eventId") Long eventId,
                          @Param("eventName") String eventName,
                          @Param("eventCategory") String eventCategory,
                          @Param("bookingId") Long bookingId,
                          @Param("now") LocalDateTime now);
}
