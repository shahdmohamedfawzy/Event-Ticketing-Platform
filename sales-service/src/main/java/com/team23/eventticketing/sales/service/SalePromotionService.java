package com.team23.eventticketing.sales.service;

import com.team23.eventticketing.sales.model.SalePromotion;
import com.team23.eventticketing.sales.repository.SalePromotionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class SalePromotionService {

    private final SalePromotionRepository salePromotionRepository;

    public SalePromotionService(SalePromotionRepository salePromotionRepository) {
        this.salePromotionRepository = salePromotionRepository;
    }

    @Transactional
    public SalePromotion create(SalePromotion salePromotion) {
        return salePromotionRepository.save(salePromotion);
    }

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
        existing.setAppliedAt(updated.getAppliedAt());
        existing.setTicketSale(updated.getTicketSale());
        existing.setPromotion(updated.getPromotion());

        return salePromotionRepository.save(existing);
    }

    @Transactional
    public void delete(Long id) {
        if (!salePromotionRepository.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        salePromotionRepository.deleteById(id);
    }
}
