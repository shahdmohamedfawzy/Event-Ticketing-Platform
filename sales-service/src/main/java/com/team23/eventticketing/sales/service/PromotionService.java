package com.team23.eventticketing.sales.service;

import com.team23.eventticketing.sales.dto.PromotionUsageDTO;
import com.team23.eventticketing.sales.model.DiscountType;
import com.team23.eventticketing.sales.model.Promotion;
import com.team23.eventticketing.sales.observer.EntityObserver;
import com.team23.eventticketing.sales.observer.MongoEventLogger;
import com.team23.eventticketing.sales.observer.TicketSaleSubject;
import com.team23.eventticketing.sales.repository.PromotionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.team23.eventticketing.sales.config.CacheUtils;
import com.team23.eventticketing.sales.observer.EntityObserver;
import com.team23.eventticketing.sales.observer.MongoEventLogger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class PromotionService implements TicketSaleSubject {

    private final List<EntityObserver> observers = new ArrayList<>();

    private final PromotionRepository promotionRepository;
    private final CacheUtils cacheUtils;
    private final List<EntityObserver> observers = new ArrayList<>();

    public PromotionService(PromotionRepository promotionRepository,
                            CacheUtils cacheUtils,
                            MongoEventLogger mongoEventLogger) {
        this.promotionRepository = promotionRepository;
        this.cacheUtils = cacheUtils;
        this.observers.add(mongoEventLogger);
    }

    private void notifyObservers(String action, Object payload) {
        for (EntityObserver o : observers) o.onEvent(action, payload);
    private final MongoEventLogger mongoEventLogger;

    public PromotionService(PromotionRepository promotionRepository,
                            MongoEventLogger mongoEventLogger) {
        this.promotionRepository = promotionRepository;
        this.mongoEventLogger    = mongoEventLogger;
        registerObserver(mongoEventLogger);
    }

    // ── GoF Subject methods ───────────────────────────────────────────────────

    @Override
    public void registerObserver(EntityObserver observer) { observers.add(observer); }

    @Override
    public void unregisterObserver(EntityObserver observer) { observers.remove(observer); }

    @Override
    public void notifyObservers(String eventType, Object payload) {
        for (EntityObserver observer : observers) observer.onEvent(eventType, payload);
    }

    // ── CRUD ─────────────────────────────────────────────────────────────────

    @Transactional
    public Promotion create(Promotion promotion) {
        Promotion saved = promotionRepository.save(promotion);

        // Observer: notify PROMOTION_CREATED
        Map<String, Object> payload = new HashMap<>();
        payload.put("promotionId",   saved.getId());
        payload.put("code",          saved.getCode());
        payload.put("discountType",  saved.getDiscountType() != null ? saved.getDiscountType().name() : null);
        payload.put("discountValue", saved.getDiscountValue());
        payload.put("maxUses",       saved.getMaxUses());
        payload.put("expiryDate",    saved.getExpiryDate() != null ? saved.getExpiryDate().toString() : null);
        payload.put("active",        saved.getActive());
        notifyObservers("PROMOTION_CREATED", payload);

        return saved;
    }

    public Promotion getById(Long id) {
        return promotionRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public List<Promotion> getAll() {
        return promotionRepository.findAll();
    }

    @Transactional
    public Promotion update(Long id, Promotion updated) {
        Promotion existing = promotionRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

        existing.setCode(updated.getCode());
        existing.setDiscountType(updated.getDiscountType());
        existing.setDiscountValue(updated.getDiscountValue());
        existing.setMaxUses(updated.getMaxUses());
        existing.setCurrentUses(updated.getCurrentUses());
        existing.setExpiryDate(updated.getExpiryDate());
        existing.setActive(updated.getActive());
        existing.setMetadata(updated.getMetadata());

        Promotion saved = promotionRepository.save(existing);

        Map<String, Object> payload = new HashMap<>();
        payload.put("promotionId", id);
        notifyObservers("PROMOTION_UPDATED", payload);

        cacheUtils.evict("sales-service::promotion::" + id);
        cacheUtils.evictByPattern("sales-service::S5-F9::*");

        return saved;
    }

    @Transactional
    public void delete(Long id) {
        if (!promotionRepository.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        promotionRepository.deleteById(id);

        Map<String, Object> payload = new HashMap<>();
        payload.put("promotionId", id);
        notifyObservers("PROMOTION_DELETED", payload);

        cacheUtils.evict("sales-service::promotion::" + id);
        cacheUtils.evictByPattern("sales-service::S5-F9::*");
    }

    public List<PromotionUsageDTO> getTopUsedPromotions(Integer limit) {
        if (limit == null || limit <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "limit must be greater than 0");
        }

        List<Object[]> rows = promotionRepository.getTopUsedPromotionsReport();
        List<PromotionUsageDTO> result = new ArrayList<>();

        for (Object[] row : rows) {
            Long promotionId = row[0] != null ? ((Number) row[0]).longValue() : null;
            String code = row[1] != null ? row[1].toString() : null;
            DiscountType discountType = row[2] != null ? DiscountType.valueOf(row[2].toString()) : null;
            Double discountValue = row[3] != null ? ((Number) row[3]).doubleValue() : 0.0;
            Integer timesUsed = row[4] != null ? ((Number) row[4]).intValue() : 0;
            Double totalDiscountGiven = row[5] != null ? ((Number) row[5]).doubleValue() : 0.0;
            Boolean active = row[6] != null ? (Boolean) row[6] : false;

            LocalDateTime expiryDate = null;
            if (row[7] != null) {
                if (row[7] instanceof Timestamp timestamp) {
                    expiryDate = timestamp.toLocalDateTime();
                } else if (row[7] instanceof LocalDateTime localDateTime) {
                    expiryDate = localDateTime;
                }
            }

            Boolean expired = expiryDate != null && expiryDate.isBefore(LocalDateTime.now());

            result.add(new PromotionUsageDTO(
                    promotionId,
                    code,
                    discountType,
                    discountValue,
                    timesUsed,
                    totalDiscountGiven,
                    active,
                    expired
            ));
        }

        if (result.size() > limit) {
            return result.subList(0, limit);
        }

        return result;
    }
}