package com.team23.eventticketing.event.repository;

import com.team23.eventticketing.event.model.BookingRef;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface BookingRepository extends JpaRepository<BookingRef, Long> {
}