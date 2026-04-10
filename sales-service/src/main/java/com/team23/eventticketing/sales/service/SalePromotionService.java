package com.team23.eventticketing.sales.service;

import com.team23.eventticketing.sales.model.*;
import com.team23.eventticketing.sales.repository.PromotionRepository;
import com.team23.eventticketing.sales.repository.SalePromotionRepository;
import com.team23.eventticketing.sales.repository.TicketSaleRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class SalePromotionService {

    private final TicketSaleRepository ticketSaleRepository;
    private final PromotionRepository promotionRepository;
    private final SalePromotionRepository salePromotionRepository;

    public SalePromotionService(TicketSaleRepository ticketSaleRepository,
                                PromotionRepository promotionRepository,
                                SalePromotionRepository salePromotionRepository) {
        this.ticketSaleRepository = ticketSaleRepository;
        this.promotionRepository = promotionRepository;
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
    @Transactional
    public TicketSale applyPromotion(Long saleId, Long promotionId) {

        // a) Find ticket sale or 404
        TicketSale sale = ticketSaleRepository.findById(saleId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Ticket sale not found with id: " + saleId));

        // b) Validate sale status is PENDING
        if (sale.getStatus() != SaleStatus.PENDING) {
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

        // f) Calculate discount
                double discount;

                if (promotion.getDiscountType() == DiscountType.PERCENTAGE) {
                    discount = sale.getAmount() * promotion.getDiscountValue() / 100;
                } else {
                    discount = promotion.getDiscountValue();
                }

        // ✅ CRITICAL: cap discount to sale amount
                discount = Math.min(discount, sale.getAmount());

        // ✅ CRITICAL: apply discount to sale
                sale.setAmount(sale.getAmount() - discount);

        // g) Create SalePromotion
                SalePromotion salePromotion = new SalePromotion();
                salePromotion.setTicketSale(sale);
                salePromotion.setPromotion(promotion);
                salePromotion.setDiscountApplied(discount);

        // h) Increment usage
                promotion.setCurrentUses(promotion.getCurrentUses() + 1);

        // i) Save
                salePromotionRepository.save(salePromotion);
                promotionRepository.save(promotion);
                ticketSaleRepository.save(sale);

// ✅ reload fresh with salePromotions included in response
        return ticketSaleRepository.findByIdWithPromotions(saleId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Ticket sale not found"));
    }
}
