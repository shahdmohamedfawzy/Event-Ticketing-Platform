package com.team23.eventticketing.sales.repository;

import com.team23.eventticketing.sales.model.SaleStatus;

import com.team23.eventticketing.sales.model.TicketSale;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface TicketSaleRepository extends JpaRepository<TicketSale, Long> {
    Optional<TicketSale> findByBookingId(Long bookingId);
    boolean existsByBookingIdAndStatus(Long bookingId, SaleStatus status);
    @Query(value = "SELECT status FROM bookings WHERE id = :bookingId", nativeQuery = true)
    String findBookingStatusByBookingId(@Param("bookingId") Long bookingId);
}
