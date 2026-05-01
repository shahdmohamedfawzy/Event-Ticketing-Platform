package com.team23.eventticketing.sales.service;

import com.team23.eventticketing.sales.dto.PromotionUsageDTO;
import com.team23.eventticketing.sales.model.DiscountType;
import com.team23.eventticketing.sales.model.Promotion;
import com.team23.eventticketing.sales.repository.PromotionRepository;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class PromotionService {

    private final PromotionRepository promotionRepository;

    public PromotionService(PromotionRepository promotionRepository) {
        this.promotionRepository = promotionRepository;
    }

    @Transactional
    public Promotion create(Promotion promotion) {
        return promotionRepository.save(promotion);
    }

    @Cacheable(value = "sales-service::promotion", key = "#id")
    public Promotion getById(Long id) {
        Promotion promotion = promotionRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (promotion.getSalePromotions() != null) {
            promotion.setSalePromotions(new ArrayList<>(promotion.getSalePromotions()));
        }
        return promotion;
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

        return promotionRepository.save(existing);
    }

    @Transactional
    public void delete(Long id) {
        if (!promotionRepository.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        promotionRepository.deleteById(id);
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
