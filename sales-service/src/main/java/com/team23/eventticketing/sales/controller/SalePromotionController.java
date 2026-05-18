package com.team23.eventticketing.sales.controller;

import com.team23.eventticketing.sales.model.SalePromotion;
import com.team23.eventticketing.sales.model.TicketSale;
import com.team23.eventticketing.sales.service.SalePromotionService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class SalePromotionController {

    private final SalePromotionService salePromotionService;

    public SalePromotionController(SalePromotionService salePromotionService) {
        this.salePromotionService = salePromotionService;
    }

    @PostMapping("/api/sale-promotions")
    public ResponseEntity<SalePromotion> create(@RequestBody SalePromotion salePromotion) {
        SalePromotion created = salePromotionService.create(salePromotion);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/api/sale-promotions/{id}")
    public ResponseEntity<SalePromotion> getById(@PathVariable Long id) {
        SalePromotion salePromotion = salePromotionService.getById(id);
        return ResponseEntity.ok(salePromotion);
    }

    @GetMapping("/api/sale-promotions")
    public ResponseEntity<List<SalePromotion>> getAll() {
        List<SalePromotion> salePromotions = salePromotionService.getAll();
        return ResponseEntity.ok(salePromotions);
    }

    @PutMapping("/api/sale-promotions/{id}")
    public ResponseEntity<SalePromotion> update(@PathVariable Long id, @RequestBody SalePromotion salePromotion) {
        SalePromotion updated = salePromotionService.update(id, salePromotion);
        return ResponseEntity.ok(updated);
    }

    @DeleteMapping("/api/sale-promotions/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        salePromotionService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/sales/{saleId}/promotions/{promotionId}")
    public ResponseEntity<TicketSale> applyPromotion(
            @PathVariable Long saleId,
            @PathVariable Long promotionId) {

        TicketSale updated = salePromotionService.applyPromotion(saleId, promotionId);
        return ResponseEntity.ok(updated);
    }
}
