package com.team23.eventticketing.sales.dto;

import com.team23.eventticketing.sales.model.DiscountType;

public class PromotionUsageDTO {

    private Long promotionId;
    private String code;
    private DiscountType discountType;
    private Double discountValue;
    private Integer timesUsed;
    private Double totalDiscountGiven;
    private Boolean active;
    private Boolean expired;

    public PromotionUsageDTO() {}

    public PromotionUsageDTO(Long promotionId, String code, DiscountType discountType, Double discountValue,
                             Integer timesUsed, Double totalDiscountGiven, Boolean active, Boolean expired) {
        this.promotionId = promotionId;
        this.code = code;
        this.discountType = discountType;
        this.discountValue = discountValue;
        this.timesUsed = timesUsed;
        this.totalDiscountGiven = totalDiscountGiven;
        this.active = active;
        this.expired = expired;
    }

    // --- Builder ---
    public static Builder builder() { return new Builder(); }

    public static class Builder {
        private Long promotionId;
        private String code;
        private DiscountType discountType;
        private Double discountValue;
        private Integer timesUsed;
        private Double totalDiscountGiven;
        private Boolean active;
        private Boolean expired;

        public Builder promotionId(Long v)           { this.promotionId = v; return this; }
        public Builder code(String v)                { this.code = v; return this; }
        public Builder discountType(DiscountType v)  { this.discountType = v; return this; }
        public Builder discountValue(Double v)       { this.discountValue = v; return this; }
        public Builder timesUsed(Integer v)          { this.timesUsed = v; return this; }
        public Builder totalDiscountGiven(Double v)  { this.totalDiscountGiven = v; return this; }
        public Builder active(Boolean v)             { this.active = v; return this; }
        public Builder expired(Boolean v)            { this.expired = v; return this; }

        public PromotionUsageDTO build() {
            return new PromotionUsageDTO(promotionId, code, discountType, discountValue,
                    timesUsed, totalDiscountGiven, active, expired);
        }
    }

    public Long getPromotionId() { return promotionId; }
    public void setPromotionId(Long promotionId) { this.promotionId = promotionId; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public DiscountType getDiscountType() { return discountType; }
    public void setDiscountType(DiscountType discountType) { this.discountType = discountType; }
    public Double getDiscountValue() { return discountValue; }
    public void setDiscountValue(Double discountValue) { this.discountValue = discountValue; }
    public Integer getTimesUsed() { return timesUsed; }
    public void setTimesUsed(Integer timesUsed) { this.timesUsed = timesUsed; }
    public Double getTotalDiscountGiven() { return totalDiscountGiven; }
    public void setTotalDiscountGiven(Double totalDiscountGiven) { this.totalDiscountGiven = totalDiscountGiven; }
    public Boolean getActive() { return active; }
    public void setActive(Boolean active) { this.active = active; }
    public Boolean getExpired() { return expired; }
    public void setExpired(Boolean expired) { this.expired = expired; }
}
