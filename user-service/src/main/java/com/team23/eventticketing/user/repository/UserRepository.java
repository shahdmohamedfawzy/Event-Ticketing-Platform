package com.team23.eventticketing.user.repository;

import com.team23.eventticketing.user.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {

    @Query(value = "SELECT COUNT(*) FROM bookings WHERE user_id = :userId AND status = 'PENDING'",
            nativeQuery = true)
    long countPendingBookingsByUserId(@Param("userId") Long userId);
}
