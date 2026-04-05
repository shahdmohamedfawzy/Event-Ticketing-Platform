package com.team23.eventticketing.sales.repository;

import com.team23.eventticketing.sales.model.Promotion;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PromotionRepository extends JpaRepository<Promotion, Long> {
}
