package com.team23.eventticketing.event.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface BookingRepository extends JpaRepository<com.team23.eventticketing.event.model.BookingRef, Long> {

    @Query(value = "SELECT status FROM bookings WHERE id = :id", nativeQuery = true)
    String findStatusById(@Param("id") Long id);

    @Query(value = "SELECT event_id FROM bookings WHERE id = :id", nativeQuery = true)
    Long findEventIdById(@Param("id") Long id);
}