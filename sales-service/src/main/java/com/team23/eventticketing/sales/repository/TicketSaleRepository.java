package com.team23.eventticketing.sales.repository;
import com.team23.eventticketing.sales.model.SaleStatus;
import com.team23.eventticketing.sales.model.TicketSale;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Optional;
import java.time.LocalDateTime;
import java.util.List;
public interface TicketSaleRepository extends JpaRepository<TicketSale, Long> {
    // eagerly loads salePromotions AND their linked promotion in one query
    @Query("SELECT DISTINCT ts FROM TicketSale ts " +
            "LEFT JOIN FETCH ts.salePromotions sp " +
            "LEFT JOIN FETCH sp.promotion " +
            "WHERE ts.id = :id")
    Optional<TicketSale> findByIdWithPromotions(@Param("id") Long id);

    @Query(value = "SELECT COUNT(*) > 0 FROM bookings WHERE id = :bookingId", nativeQuery = true)
    boolean existsBookingById(@Param("bookingId") Long bookingId);

    @Query(value = "SELECT status FROM bookings WHERE id = :bookingId", nativeQuery = true)
    String findBookingStatusByBookingId(@Param("bookingId") Long bookingId);

    @Query(value = """
    SELECT b.user_id, b.total_amount
    FROM bookings b
    WHERE b.id = :bookingId
""", nativeQuery = true)
    Object[] findBookingDataById(@Param("bookingId") Long bookingId);

    boolean existsByBookingId(Long bookingId);

    Optional<TicketSale> findByBookingId(Long bookingId);
    List<TicketSale> findByStatusAndCreatedAtBetweenOrderByCreatedAtDesc(
            SaleStatus status,
            LocalDateTime start,
            LocalDateTime end
    );

    List<TicketSale> findByCreatedAtBetweenOrderByCreatedAtDesc(LocalDateTime start, LocalDateTime end);

    @Query(value = "SELECT * FROM ticket_sales WHERE status = CAST(:status AS varchar)::sale_status AND created_at BETWEEN :start AND :end ORDER BY created_at DESC", nativeQuery = true)
    List<TicketSale> findByStatusNativeAndCreatedAtBetween(
            @Param("status") String status,
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end
    );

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


    // S5-F12 refund window policy queries
    @Query(value = """
            SELECT e.event_date
            FROM ticket_sales ts
            JOIN bookings b ON b.id = ts.booking_id
            JOIN events e ON e.id = b.event_id
            WHERE ts.id = :saleId
            """, nativeQuery = true)
    LocalDateTime findEventDateBySaleId(@Param("saleId") Long saleId);

    @Query(value = """
            SELECT b.event_id
            FROM ticket_sales ts
            JOIN bookings b ON b.id = ts.booking_id
            WHERE ts.id = :saleId
            """, nativeQuery = true)
    Long findEventIdBySaleId(@Param("saleId") Long saleId);

    @Query(value = "SELECT COUNT(*) > 0 FROM ticket_sales WHERE id = :id", nativeQuery = true)
    boolean existsByIdNative(@Param("id") Long id);
    @Query(value = """
    SELECT
        COALESCE(bi.metadata->>'ticketTier', 'UNSPECIFIED') AS tier,
        SUM(bi.unit_price * bi.quantity)                    AS totalRevenue,
        COUNT(DISTINCT ts.id)                               AS saleCount,
        SUM(bi.quantity)                                    AS ticketsSold
    FROM ticket_sales ts
    JOIN bookings b        ON b.id = ts.booking_id
    JOIN booking_items bi  ON bi.booking_id = b.id
    WHERE ts.status = 'COMPLETED'
      AND ts.created_at BETWEEN :startDate AND :endDate
    GROUP BY COALESCE(bi.metadata->>'ticketTier', 'UNSPECIFIED')
    """, nativeQuery = true)
    List<Object[]> findTierRevenue(
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate
    );

    @Query(value = "SELECT COALESCE(SUM(amount), 0) FROM ticket_sales " +
            "WHERE user_id = :userId AND status = 'COMPLETED' " +
            "AND created_at BETWEEN :start AND :end", nativeQuery = true)
    BigDecimal getUserSalesTotal(@Param("userId") Long userId,
                                 @Param("start") LocalDateTime start,
                                 @Param("end") LocalDateTime end);
}
