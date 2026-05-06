package com.team23.eventticketing.booking.repository;

import org.springframework.data.neo4j.core.Neo4jClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Bypasses Spring Data Neo4j 8.x's broken @Query metadata resolution for
 * primitive return types by using Neo4jClient directly. Hosts the two
 * mutating Cypher operations behind S3-F11:
 *   - isBookingRecorded — idempotency check (§10.3.2 step d)
 *   - upsertAttendance  — atomic graph mutation (§10.3.2 step g)
 */
@Repository
public class AttendanceGraphClient {

    private final Neo4jClient neo4jClient;

    public AttendanceGraphClient(Neo4jClient neo4jClient) {
        this.neo4jClient = neo4jClient;
    }

    public boolean isBookingRecorded(Long bookingId) {
        return neo4jClient.query(
                "MATCH ()-[r:ATTENDED]->() " +
                "WHERE $bookingId IN coalesce(r.recorded_booking_ids, []) " +
                "RETURN count(r) AS cnt")
                .bind(bookingId).to("bookingId")
                .fetchAs(Long.class)
                .one()
                .map(c -> c > 0)
                .orElse(false);
    }

    public void upsertAttendance(Long userId, String userName,
                                 Long eventId, String eventName, String eventCategory,
                                 Long bookingId, LocalDateTime now) {
        neo4jClient.query(
                "MERGE (u:User {userId: $userId}) " +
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
                .bindAll(Map.of(
                        "userId", userId,
                        "userName", userName == null ? "" : userName,
                        "eventId", eventId,
                        "eventName", eventName == null ? "" : eventName,
                        "eventCategory", eventCategory == null ? "" : eventCategory,
                        "bookingId", bookingId,
                        "now", now))
                .run();
    }

    public List<RecommendationScore> findRecommendationScores(Long userId, int limit) {
        return neo4jClient.query("""
                MATCH (target:User {userId: $userId})-[:ATTENDED]->(shared:Event)<-[:ATTENDED]-(similar:User)
                MATCH (similar)-[:ATTENDED]->(recommended:Event)
                WHERE NOT (target)-[:ATTENDED]->(recommended)
                RETURN recommended.eventId AS eventId, count(DISTINCT similar) AS score
                ORDER BY score DESC, eventId ASC
                LIMIT $limit
                """)
                .bind(userId).to("userId")
                .bind(limit).to("limit")
                .fetchAs(RecommendationScore.class)
                .mappedBy((typeSystem, record) -> new RecommendationScore(
                        record.get("eventId").asLong(),
                        record.get("score").asLong()))
                .all()
                .stream()
                .toList();
    }

    public record RecommendationScore(Long eventId, Long score) {
    }
}
