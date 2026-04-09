package com.team23.eventticketing.sales.repository;

import com.team23.eventticketing.sales.model.SaleStatus;
import com.team23.eventticketing.sales.model.TicketSale;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface TicketSaleRepository extends JpaRepository<TicketSale, Long> {
    List<TicketSale> findByStatusAndCreatedAtBetween(
            SaleStatus status,
            LocalDateTime start,
            LocalDateTime end
    );

    List<TicketSale> findByCreatedAtBetween(LocalDateTime start, LocalDateTime end);
}
