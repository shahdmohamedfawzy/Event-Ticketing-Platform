package com.team23.eventticketing.user.repository;

import com.team23.eventticketing.user.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    //Query for S1-F3 Booking summary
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
}
