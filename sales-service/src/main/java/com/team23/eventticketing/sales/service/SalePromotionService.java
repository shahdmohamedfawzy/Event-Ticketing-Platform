package com.team23.eventticketing.sales.service;

import com.team23.eventticketing.sales.config.CacheUtils;
import com.team23.eventticketing.sales.model.*;
import com.team23.eventticketing.sales.observer.EntityObserver;
import com.team23.eventticketing.sales.observer.MongoEventLogger;
import com.team23.eventticketing.sales.observer.TicketSaleSubject;
import com.team23.eventticketing.sales.repository.PromotionRepository;
import com.team23.eventticketing.sales.repository.SalePromotionRepository;
import com.team23.eventticketing.sales.repository.TicketSaleRepository;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class SalePromotionService implements TicketSaleSubject {

    private final List<EntityObserver> observers = new ArrayList<>();

    private final TicketSaleRepository     ticketSaleRepository;
    private final SalePromotionRepository  salePromotionRepository;
    private final PromotionRepository      promotionRepository;
    private final MongoEventLogger mongoEventLogger;
    private final CacheUtils cacheUtils;

    public SalePromotionService(TicketSaleRepository ticketSaleRepository,
                                SalePromotionRepository salePromotionRepository,
                                PromotionRepository promotionRepository,
                                MongoEventLogger mongoEventLogger,
                                CacheUtils cacheUtils) {
        this.ticketSaleRepository    = ticketSaleRepository;
        this.salePromotionRepository = salePromotionRepository;
        this.promotionRepository     = promotionRepository;
        this.mongoEventLogger        = mongoEventLogger;
        this.cacheUtils              = cacheUtils;
        // Each service owns its own MongoEventLogger instance
        registerObserver(mongoEventLogger);
    }

    // ── GoF Subject methods ───────────────────────────────────────────────────

    @Override
    public void registerObserver(EntityObserver observer) {
        observers.add(observer);
    }

    @Override
    public void unregisterObserver(EntityObserver observer) {
        observers.remove(observer);
    }

    @Override
    public void notifyObservers(String eventType, Object payload) {
        for (EntityObserver observer : observers) {
            observer.onEvent(eventType, payload);
        }
    }

    @Transactional
    public SalePromotion create(SalePromotion salePromotion) {
        SalePromotion saved = salePromotionRepository.save(salePromotion);

        // Observer: notify SALE_PROMOTION_CREATED
        Map<String, Object> payload = new HashMap<>();
        payload.put("salePromotionId", saved.getId());
        payload.put("saleId",    saved.getTicketSale() != null ? saved.getTicketSale().getId() : null);
        payload.put("method",    saved.getTicketSale() != null && saved.getTicketSale().getMethod() != null
                ? saved.getTicketSale().getMethod().name() : null);
        payload.put("amount",    saved.getTicketSale() != null ? saved.getTicketSale().getAmount() : null);
        payload.put("discount",  saved.getDiscountApplied());
        notifyObservers("SALE_PROMOTION_CREATED", payload);

        return saved;
    }

    @Cacheable(value = "sales-service::sale-promotion", key = "#id")
    public SalePromotion getById(Long id) {
        return salePromotionRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public List<SalePromotion> getAll() {
        return salePromotionRepository.findAll();
    }

    @Transactional
    public SalePromotion update(Long id, SalePromotion updated) {
        SalePromotion existing = salePromotionRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

        existing.setDiscountApplied(updated.getDiscountApplied());
        // only update appliedAt if explicitly provided, keep existing value otherwise
        if (updated.getAppliedAt() != null) {
            existing.setAppliedAt(updated.getAppliedAt());
        }
        existing.setTicketSale(updated.getTicketSale());
        existing.setPromotion(updated.getPromotion());

        SalePromotion saved = salePromotionRepository.save(existing);

        // Observer: notify SALE_PROMOTION_UPDATED
        Map<String, Object> payload = new HashMap<>();
        payload.put("salePromotionId", saved.getId());
        payload.put("saleId",    saved.getTicketSale() != null ? saved.getTicketSale().getId() : null);
        payload.put("method",    saved.getTicketSale() != null && saved.getTicketSale().getMethod() != null
                ? saved.getTicketSale().getMethod().name() : null);
        payload.put("amount",    saved.getTicketSale() != null ? saved.getTicketSale().getAmount() : null);
        payload.put("discount",  saved.getDiscountApplied());
        notifyObservers("SALE_PROMOTION_UPDATED", payload);

        // Cache invalidation
        // a) sale-promotion detail entry for this specific id
        cacheUtils.evict("salePromotionDetail::" + id);

        // b) S5-F8 wildcard — sale-promotion list cache
        cacheUtils.evictByPattern("salePromotions::*");

        // c) S5-F9 wildcard — sale details (affected because discount changes)
        cacheUtils.evictByPattern("ticketSaleDetail::*");

        return saved;
    }

    @Transactional
    public void delete(Long id) {
        SalePromotion existing = salePromotionRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

        // Capture payload before deletion
        Map<String, Object> payload = new HashMap<>();
        payload.put("salePromotionId", existing.getId());
        payload.put("saleId",    existing.getTicketSale() != null ? existing.getTicketSale().getId() : null);
        payload.put("method",    existing.getTicketSale() != null && existing.getTicketSale().getMethod() != null
                ? existing.getTicketSale().getMethod().name() : null);
        payload.put("amount",    existing.getTicketSale() != null ? existing.getTicketSale().getAmount() : null);
        payload.put("discount",  existing.getDiscountApplied());

        salePromotionRepository.deleteById(id);

        // Observer: notify SALE_PROMOTION_DELETED
        notifyObservers("SALE_PROMOTION_DELETED", payload);

        // Cache invalidation
        // a) sale-promotion detail entry for this specific id
        cacheUtils.evict("salePromotionDetail::" + id);

        // b) S5-F8 wildcard — sale-promotion list cache
        cacheUtils.evictByPattern("salePromotions::*");

        // c) S5-F9 wildcard — sale details (affected because discount removed)
        cacheUtils.evictByPattern("ticketSaleDetail::*");
    }


    @Transactional
    public TicketSale applyPromotion(Long saleId, Long promotionId) {

        // a) Find ticket sale or 404
        TicketSale sale = ticketSaleRepository.findById(saleId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Ticket sale not found with id: " + saleId));

        // b) Validate sale status is PENDING
        if (sale.getStatus() != SaleStatus.PAYMENT_PENDING) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Cannot apply promotion to a completed/cancelled sale");
        }

        // c) Find promotion or 404
        Promotion promotion = promotionRepository.findById(promotionId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Promotion not found with id: " + promotionId));

        // d) Validate promotion is usable
        if (!promotion.getActive()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Promotion is not active");
        }
        if (promotion.getExpiryDate().isBefore(LocalDateTime.now())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Promotion has expired");
        }
        if (promotion.getCurrentUses() >= promotion.getMaxUses()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Promotion usage limit reached");
        }

        // e) Check for duplicate using the actual relationship objects
        if (salePromotionRepository.existsByTicketSaleAndPromotion(sale, promotion)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Promotion already applied");
        }

        // f) Calculate discount based on type
        double discount;

        if (promotion.getDiscountType() == DiscountType.PERCENTAGE) {
            discount = sale.getAmount().multiply(java.math.BigDecimal.valueOf(promotion.getDiscountValue())).divide(java.math.BigDecimal.valueOf(100)).doubleValue();

            // cap percentage too (safe)
            discount = Math.min(discount, sale.getAmount().doubleValue());

        } else {
            discount = Math.min(promotion.getDiscountValue(), sale.getAmount().doubleValue());
        }
        // g) Create SalePromotion join entity
        SalePromotion salePromotion = new SalePromotion();
        salePromotion.setTicketSale(sale);
        salePromotion.setPromotion(promotion);
        salePromotion.setDiscountApplied(discount);

        // h) Increment promotion currentUses
        promotion.setCurrentUses(promotion.getCurrentUses() + 1);

        // i) Save all
        salePromotionRepository.save(salePromotion);
        promotionRepository.save(promotion);
        ticketSaleRepository.save(sale);

        // j) Reload fresh with salePromotions included in response
        TicketSale saved = ticketSaleRepository.findByIdWithPromotions(saleId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Ticket sale not found"));

        // 6. ── Observer: notify PROMOTION_APPLIED (method + amount non-null) ──
        Map<String, Object> payload = new HashMap<>();
        payload.put("saleId",      saved.getId());
        payload.put("userId",      saved.getUserId());
        payload.put("bookingId",   saved.getBookingId());
        payload.put("method",      saved.getMethod().name());  // PaymentMethod enum, non-null
        payload.put("amount",      saved.getAmount());          // Double, non-null
        payload.put("promotionId", promotionId);
        payload.put("discount",    discount);
        notifyObservers("PROMOTION_APPLIED", payload);

        // 7. ── Cache invalidation ─────────────────────────────────────────────
        // a) ticket-sale detail entry for this specific id
        cacheUtils.evict("ticketSaleDetail::" + saleId);

        // b) feature wildcards — list/search caches that may hold this sale
        cacheUtils.evictByPattern("ticketSales::*");
        cacheUtils.evictByPattern("ticketSalesByEvent::*");

        // c) cross-service: event-service S2-F12 (seat availability counts)
        cacheUtils.evictByPattern("event-service::eventAvailability::*");

        return saved;
    }
}

