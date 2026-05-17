package com.team23.eventticketing.sales.repository;

import com.team23.eventticketing.sales.model.Promotion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface PromotionRepository extends JpaRepository<Promotion, Long> {

    @SuppressWarnings("SqlNoDataSourceInspection")
    @Query(
            value = "SELECT " +
                    "p.id, " +
                    "p.code, " +
                    "p.discount_type, " +
                    "p.discount_value, " +
                    "p.current_uses, " +
                    "COALESCE(SUM(sp.discount_applied), 0), " +
                    "p.active, " +
                    "p.expiry_date " +
                    "FROM promotions p " +
                    "LEFT JOIN sale_promotions sp ON p.id = sp.promotion_id " +
                    "GROUP BY p.id, p.code, p.discount_type, p.discount_value, p.current_uses, p.active, p.expiry_date " +
                    "ORDER BY p.current_uses DESC, p.id ASC",
            nativeQuery = true
    )
    List<Object[]> getTopUsedPromotionsReport();
}
