package com.team23.eventticketing.sales.controller;

import com.team23.eventticketing.sales.dto.PromotionUsageDTO;
import com.team23.eventticketing.sales.model.Promotion;
import com.team23.eventticketing.sales.service.PromotionService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping({"/api/promotions", "/api/sales/promotions"})
public class PromotionController {

    private final PromotionService promotionService;

    public PromotionController(PromotionService promotionService) {
        this.promotionService = promotionService;
    }

    @PostMapping
    public ResponseEntity<Promotion> create(@RequestBody Promotion promotion) {
        Promotion created = promotionService.create(promotion);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Promotion> getById(@PathVariable Long id) {
        Promotion promotion = promotionService.getById(id);
        return ResponseEntity.ok(promotion);
    }

    @GetMapping
    public ResponseEntity<List<Promotion>> getAll() {
        List<Promotion> promotions = promotionService.getAll();
        return ResponseEntity.ok(promotions);
    }

    @PutMapping("/{id}")
    public ResponseEntity<Promotion> update(@PathVariable Long id, @RequestBody Promotion promotion) {
        Promotion updated = promotionService.update(id, promotion);
        return ResponseEntity.ok(updated);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        promotionService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/top-used")
    public ResponseEntity<List<PromotionUsageDTO>> getTopUsedPromotions(@RequestParam Integer limit) {
        List<PromotionUsageDTO> result = promotionService.getTopUsedPromotions(limit);
        return ResponseEntity.ok(result);
    }
}
