package com.team23.eventticketing.sales.dto;

import com.team23.eventticketing.sales.model.PaymentMethod;
import com.team23.eventticketing.sales.model.SaleStatus;

import java.time.LocalDateTime;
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

    public static class AppliedPromotionDTO {

        private String promotionCode;   // matches test: promotionCode
        private String discountType;    // matches test: discountType
        private Double discountApplied; // matches test: discountApplied
        private LocalDateTime appliedAt;// matches test: appliedAt

        public AppliedPromotionDTO() {}

        public String getPromotionCode() { return promotionCode; }
        public void setPromotionCode(String promotionCode) { this.promotionCode = promotionCode; }

        public String getDiscountType() { return discountType; }
        public void setDiscountType(String discountType) { this.discountType = discountType; }

        public Double getDiscountApplied() { return discountApplied; }
        public void setDiscountApplied(Double discountApplied) { this.discountApplied = discountApplied; }

        public LocalDateTime getAppliedAt() { return appliedAt; }
        public void setAppliedAt(LocalDateTime appliedAt) { this.appliedAt = appliedAt; }
    }

    // --- Builder ---
    public static Builder builder() { return new Builder(); }

    public static class Builder {
        private Long saleId;
        private Long bookingId;
        private Long userId;
        private Double originalAmount;
        private com.team23.eventticketing.sales.model.PaymentMethod method;
        private com.team23.eventticketing.sales.model.SaleStatus status;
        private java.util.Map<String, Object> transactionDetails;
        private java.util.List<AppliedPromotionDTO> appliedPromotions;
        private Double totalDiscount;
        private Double finalAmount;

        public Builder saleId(Long v)                                    { this.saleId = v; return this; }
        public Builder bookingId(Long v)                                 { this.bookingId = v; return this; }
        public Builder userId(Long v)                                    { this.userId = v; return this; }
        public Builder originalAmount(Double v)                          { this.originalAmount = v; return this; }
        public Builder method(com.team23.eventticketing.sales.model.PaymentMethod v) { this.method = v; return this; }
        public Builder status(com.team23.eventticketing.sales.model.SaleStatus v)   { this.status = v; return this; }
        public Builder transactionDetails(java.util.Map<String, Object> v)          { this.transactionDetails = v; return this; }
        public Builder appliedPromotions(java.util.List<AppliedPromotionDTO> v)     { this.appliedPromotions = v; return this; }
        public Builder totalDiscount(Double v)                           { this.totalDiscount = v; return this; }
        public Builder finalAmount(Double v)                             { this.finalAmount = v; return this; }

        public SaleDetailsDTO build() {
            SaleDetailsDTO dto = new SaleDetailsDTO();
            dto.setSaleId(saleId);
            dto.setBookingId(bookingId);
            dto.setUserId(userId);
            dto.setOriginalAmount(originalAmount);
            dto.setMethod(method);
            dto.setStatus(status);
            dto.setTransactionDetails(transactionDetails);
            dto.setAppliedPromotions(appliedPromotions);
            dto.setTotalDiscount(totalDiscount);
            dto.setFinalAmount(finalAmount);
            return dto;
        }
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
