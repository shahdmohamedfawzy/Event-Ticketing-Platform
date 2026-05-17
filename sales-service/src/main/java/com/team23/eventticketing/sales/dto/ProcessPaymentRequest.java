package com.team23.eventticketing.sales.dto;

import com.team23.eventticketing.sales.model.PaymentMethod;

public class ProcessPaymentRequest {
    private PaymentMethod method;
    private String cardLastFour;

    public PaymentMethod getMethod() {
        return method;
    }

    public String getCardLastFour() {
        return cardLastFour;
    }

    public void validate() {
        if (method == PaymentMethod.CREDIT_CARD && (cardLastFour == null || cardLastFour.isBlank())) {
            throw new IllegalArgumentException("cardLastFour is required for credit card payments");
        }
    }
}

