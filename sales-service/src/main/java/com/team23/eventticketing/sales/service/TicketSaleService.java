package com.team23.eventticketing.sales.service;

import com.team23.eventticketing.sales.dto.SaleDetailsDTO;
import com.team23.eventticketing.sales.model.TicketSale;
import com.team23.eventticketing.sales.repository.TicketSaleRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class TicketSaleService {

    private final TicketSaleRepository ticketSaleRepository;

    public TicketSaleService(TicketSaleRepository ticketSaleRepository) {
        this.ticketSaleRepository = ticketSaleRepository;
    }

    @Transactional
    public TicketSale create(TicketSale ticketSale) {
        return ticketSaleRepository.save(ticketSale);
    }

    public TicketSale getById(Long id) {
        return ticketSaleRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public List<TicketSale> getAll() {
        return ticketSaleRepository.findAll();
    }

    @Transactional
    public TicketSale update(Long id, TicketSale updated) {
        TicketSale existing = ticketSaleRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

        existing.setBookingId(updated.getBookingId());
        existing.setUserId(updated.getUserId());
        existing.setAmount(updated.getAmount());
        existing.setMethod(updated.getMethod());
        existing.setStatus(updated.getStatus());
        existing.setTransactionDetails(updated.getTransactionDetails());

        return ticketSaleRepository.save(existing);
    }

    @Transactional
    public void delete(Long id) {
        if (!ticketSaleRepository.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        ticketSaleRepository.deleteById(id);
    }

    public SaleDetailsDTO getSaleDetails(Long saleId) {
        TicketSale sale = ticketSaleRepository.findByIdWithPromotions(saleId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Ticket sale not found with id: " + saleId));

        List<SaleDetailsDTO.AppliedPromotionDTO> appliedPromotions = sale.getSalePromotions()
                .stream()
                .map(sp -> {
                    SaleDetailsDTO.AppliedPromotionDTO promo = new SaleDetailsDTO.AppliedPromotionDTO();
                    promo.setPromotionCode(sp.getPromotion().getCode());
                    promo.setDiscountType(sp.getPromotion().getDiscountType().name());
                    promo.setDiscountApplied(sp.getDiscountApplied());
                    promo.setAppliedAt(sp.getAppliedAt());
                    return promo;
                })
                .toList();

        double totalDiscount = appliedPromotions.stream()
                .mapToDouble(SaleDetailsDTO.AppliedPromotionDTO::getDiscountApplied)
                .sum();

        SaleDetailsDTO dto = new SaleDetailsDTO();
        dto.setSaleId(sale.getId());
        dto.setBookingId(sale.getBookingId());
        dto.setUserId(sale.getUserId());
        dto.setOriginalAmount(sale.getAmount());
        dto.setMethod(sale.getMethod());
        dto.setStatus(sale.getStatus());
        dto.setTransactionDetails(sale.getTransactionDetails());
        dto.setAppliedPromotions(appliedPromotions);
        dto.setTotalDiscount(totalDiscount);
        dto.setFinalAmount(sale.getAmount() - totalDiscount);

        return dto;
    }
}
