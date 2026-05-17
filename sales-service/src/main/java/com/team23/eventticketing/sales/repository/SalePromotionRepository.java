package com.team23.eventticketing.sales.repository;

import com.team23.eventticketing.sales.model.Promotion;
import com.team23.eventticketing.sales.model.SalePromotion;
import com.team23.eventticketing.sales.model.TicketSale;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SalePromotionRepository extends JpaRepository<SalePromotion, Long> {

    boolean existsByTicketSaleAndPromotion(TicketSale sale, Promotion promotion);
}

