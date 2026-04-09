package com.team23.eventticketing.user.repository;

import com.team23.eventticketing.user.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    @Query(value = "SELECT * FROM users WHERE jsonb_extract_path_text(preferences, :key) = :value", nativeQuery = true)
    List<User> findUsersByPreference(@Param("key") String key, @Param("value") String value);


    @Query(value = """
            SELECT u.id, u.name, SUM(b.total_amount) AS totalSpent, COUNT(b.id) AS bookingCount
            FROM users u
            JOIN bookings b ON b.user_id = u.id
            WHERE b.status = 'COMPLETED'
              AND b.booking_date BETWEEN :startDate AND :endDate
            GROUP BY u.id, u.name
            ORDER BY totalSpent DESC
            LIMIT :limit
            """, nativeQuery = true)
    List<Object[]> findTopAttendeesBySpending(
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate,
            @Param("limit") int limit
    );
}
