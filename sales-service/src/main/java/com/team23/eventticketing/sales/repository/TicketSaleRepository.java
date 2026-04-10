package com.team23.eventticketing.sales.repository;
import com.team23.eventticketing.sales.model.SaleStatus;
import com.team23.eventticketing.sales.model.TicketSale;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface TicketSaleRepository extends JpaRepository<TicketSale, Long> {

    @Query("SELECT ts FROM TicketSale ts " +
            "LEFT JOIN FETCH ts.salePromotions sp " +
            "LEFT JOIN FETCH sp.promotion " +
            "WHERE ts.id = :id")
    Optional<TicketSale> findByIdWithPromotions(@Param("id") Long id);
}
import java.util.Optional;
import java.time.LocalDateTime;
import java.util.List;

public interface TicketSaleRepository extends JpaRepository<TicketSale, Long> {
    Optional<TicketSale> findByBookingId(Long bookingId);
    boolean existsByBookingIdAndStatus(Long bookingId, SaleStatus status);
    @Query(value = "SELECT status FROM bookings WHERE id = :bookingId", nativeQuery = true)
    String findBookingStatusByBookingId(@Param("bookingId") Long bookingId);
  
    List<TicketSale> findByStatusAndCreatedAtBetween(
            SaleStatus status,
            LocalDateTime start,
            LocalDateTime end
    );

    List<TicketSale> findByCreatedAtBetween(LocalDateTime start, LocalDateTime end);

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

    @SuppressWarnings("SqlNoDataSourceInspection")
    @Query(value = """
            SELECT COUNT(*) > 0
            FROM users u
            WHERE u.id = :userId
            """, nativeQuery = true)
    boolean existsUserById(@Param("userId") Long userId);

    @SuppressWarnings("SqlNoDataSourceInspection")
    @Query(value = """
            SELECT ts.method, COUNT(ts.id), COALESCE(SUM(ts.amount), 0)
            FROM ticket_sales ts
            WHERE ts.user_id = :userId
              AND ts.status = 'COMPLETED'
            GROUP BY ts.method
            """, nativeQuery = true)
    List<Object[]> getCompletedSalesSummaryGroupedByMethod(@Param("userId") Long userId);
}
