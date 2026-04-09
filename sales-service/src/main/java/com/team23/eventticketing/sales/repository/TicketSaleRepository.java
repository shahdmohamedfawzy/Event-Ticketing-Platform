package com.team23.eventticketing.sales.repository;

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
