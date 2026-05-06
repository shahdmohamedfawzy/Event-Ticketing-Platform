package com.team23.eventticketing.user.repository;

import com.team23.eventticketing.user.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    boolean existsByEmail(String email);

    boolean existsByPhone(String phone);

    Optional<User> findByEmail(String email);

    @Modifying
    @Transactional
    @Query(value = "SELECT setval('users_id_seq', COALESCE((SELECT MAX(id) FROM users), 0) + 1, false)", nativeQuery = true)
    void syncSequence();

    @Query(value = """
        SELECT * FROM users u
        WHERE 
        (CAST(:name AS text) IS NULL OR u.name ILIKE CONCAT('%', CAST(:name AS text), '%'))
        AND (CAST(:email AS text) IS NULL OR u.email ILIKE CONCAT('%', CAST(:email AS text), '%'))
        AND (CAST(:role AS text) IS NULL OR CAST(u.role AS text) = CAST(:role AS text))
        """, nativeQuery = true)
    List<User> searchUsers(
            @Param("name") String name,
            @Param("email") String email,
            @Param("role") String role
    );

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

    @Query(value = "SELECT " +
            "u.id, " +
            "u.name, " +
            "COUNT(b.id) AS total_bookings, " +
            "COUNT(CASE WHEN b.status = 'COMPLETED' THEN 1 END) AS completed_bookings, " +
            "COUNT(CASE WHEN b.status = 'CANCELLED' THEN 1 END) AS cancelled_bookings, " +
            "COALESCE(SUM(CASE WHEN b.status = 'COMPLETED' THEN b.total_amount END), 0) AS total_spent, " +
            "COALESCE(AVG(CASE WHEN b.status = 'COMPLETED' THEN b.total_amount END), 0) AS average_booking_amount " +
            "FROM users u " +
            "LEFT JOIN bookings b ON u.id = b.user_id " +
            "WHERE u.id = :userId " +
            "GROUP BY u.id, u.name", nativeQuery = true)
    List<Object[]> getUserBookingSummaryNative(@Param("userId") Long userId);

    @Query(value = """
        SELECT u.*
        FROM users u
        JOIN bookings b ON b.user_id = u.id
        WHERE u.preferences ->> 'favoriteCategory' = :category
          AND b.status = 'COMPLETED'
        GROUP BY u.id
        HAVING COUNT(b.id) >= :minBookings
        """, nativeQuery = true)
    List<User> findUsersByCategoryAndMinBookings(
            @Param("category") String category,
            @Param("minBookings") int minBookings
    );

    @Query("SELECT u FROM User u LEFT JOIN FETCH u.favoriteVenues WHERE u.id = :id")
    Optional<User> findWithFavoriteVenuesById(@Param("id") Long id);

    @Query(value = "SELECT COUNT(*) FROM bookings WHERE user_id = :userId AND status IN ('PENDING', 'CONFIRMED')",
            nativeQuery = true)
    long countActiveBookingsByUserId(@Param("userId") Long userId);
}