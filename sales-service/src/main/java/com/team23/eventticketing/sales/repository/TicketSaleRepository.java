package com.team23.eventticketing.sales.repository;

import com.team23.eventticketing.sales.model.TicketSale;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface TicketSaleRepository extends JpaRepository<TicketSale, Long> {

    @Query(value = """
            SELECT COUNT(*) > 0
            FROM users u
            WHERE u.id = :userId
            """, nativeQuery = true)
    boolean existsUserById(@Param("userId") Long userId);

    @Query(value = """
            SELECT ts.method, COUNT(ts.id), COALESCE(SUM(ts.amount), 0)
            FROM ticket_sales ts
            WHERE ts.user_id = :userId
              AND ts.status = 'COMPLETED'
            GROUP BY ts.method
            """, nativeQuery = true)
    List<Object[]> getCompletedSalesSummaryGroupedByMethod(@Param("userId") Long userId);
}