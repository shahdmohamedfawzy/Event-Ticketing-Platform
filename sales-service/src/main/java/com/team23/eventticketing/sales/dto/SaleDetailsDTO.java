package com.team23.eventticketing.sales.dto;

import com.team23.eventticketing.sales.model.PaymentMethod;
import com.team23.eventticketing.sales.model.SaleStatus;

import java.util.List;
import java.util.Map;

public class SaleDetailsDTO {

    private Long saleId;
    private Long bookingId;
    private Long userId;
    private Double originalAmount;
    private PaymentMethod method;
    private SaleStatus status;
    private Map<String, Object> transactionDetails;
    private List<AppliedPromotionDTO> appliedPromotions;
    private Double totalDiscount;
    private Double finalAmount;

    // --- Nested DTO ---
    public static class AppliedPromotionDTO {
        private String promotionCode;
        private String discountType;
        private Double discountApplied;
        private java.time.LocalDateTime appliedAt;

        public AppliedPromotionDTO() {}

        public String getPromotionCode() { return promotionCode; }
        public void setPromotionCode(String promotionCode) { this.promotionCode = promotionCode; }

        public String getDiscountType() { return discountType; }
        public void setDiscountType(String discountType) { this.discountType = discountType; }

        public Double getDiscountApplied() { return discountApplied; }
        public void setDiscountApplied(Double discountApplied) { this.discountApplied = discountApplied; }

        public java.time.LocalDateTime getAppliedAt() { return appliedAt; }
        public void setAppliedAt(java.time.LocalDateTime appliedAt) { this.appliedAt = appliedAt; }
    }

    public SaleDetailsDTO() {}

    public Long getSaleId() { return saleId; }
    public void setSaleId(Long saleId) { this.saleId = saleId; }

    public Long getBookingId() { return bookingId; }
    public void setBookingId(Long bookingId) { this.bookingId = bookingId; }

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }

    public Double getOriginalAmount() { return originalAmount; }
    public void setOriginalAmount(Double originalAmount) { this.originalAmount = originalAmount; }

    public PaymentMethod getMethod() { return method; }
    public void setMethod(PaymentMethod method) { this.method = method; }

    public SaleStatus getStatus() { return status; }
    public void setStatus(SaleStatus status) { this.status = status; }

    public Map<String, Object> getTransactionDetails() { return transactionDetails; }
    public void setTransactionDetails(Map<String, Object> transactionDetails) { this.transactionDetails = transactionDetails; }

    public List<AppliedPromotionDTO> getAppliedPromotions() { return appliedPromotions; }
    public void setAppliedPromotions(List<AppliedPromotionDTO> appliedPromotions) { this.appliedPromotions = appliedPromotions; }

    public Double getTotalDiscount() { return totalDiscount; }
    public void setTotalDiscount(Double totalDiscount) { this.totalDiscount = totalDiscount; }

    public Double getFinalAmount() { return finalAmount; }
    public void setFinalAmount(Double finalAmount) { this.finalAmount = finalAmount; }
}