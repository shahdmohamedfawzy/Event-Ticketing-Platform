package com.team23.eventticketing.sales.repository;

import com.team23.eventticketing.sales.model.TicketSale;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface TicketSaleRepository extends JpaRepository<TicketSale, Long> {

    @SuppressWarnings("SqlNoDataSourceInspection")
    @Query(
            value = "SELECT " +
                    "COALESCE(SUM(CASE WHEN status = 'COMPLETED' THEN amount ELSE 0 END), 0), " +
                    "COALESCE(COUNT(CASE WHEN status = 'COMPLETED' THEN 1 END), 0), " +
                    "COALESCE(SUM(CASE WHEN status = 'REFUNDED' THEN amount ELSE 0 END), 0), " +
                    "COALESCE(COUNT(CASE WHEN status = 'REFUNDED' THEN 1 END), 0) " +
                    "FROM ticket_sales " +
                    "WHERE created_at >= :startDateTime " +
                    "AND created_at < :endDateTime",
            nativeQuery = true
    )
    List<Object[]> getRevenueReportByDateRange(@Param("startDateTime") LocalDateTime startDateTime,
                                               @Param("endDateTime") LocalDateTime endDateTime);
}