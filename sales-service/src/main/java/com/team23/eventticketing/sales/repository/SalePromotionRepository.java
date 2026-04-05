package com.team23.eventticketing.sales.repository;

import com.team23.eventticketing.sales.model.SalePromotion;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SalePromotionRepository extends JpaRepository<SalePromotion, Long> {
}
