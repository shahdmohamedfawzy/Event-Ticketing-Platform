package com.team23.eventticketing.booking.repository;

import com.team23.eventticketing.booking.model.BookingItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

@Repository
public interface BookingItemRepository extends JpaRepository<BookingItem, Long> {
    @Query("SELECT COALESCE(MAX(b.eventOrder), 0) FROM BookingItem b WHERE b.booking.id = :bookingId")
    int findMaxEventOrder(@Param("bookingId") Long bookingId);
}
