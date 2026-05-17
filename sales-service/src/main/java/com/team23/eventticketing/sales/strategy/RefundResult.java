package com.team23.eventticketing.sales.strategy;

public class RefundResult {
    private final double amount;
    private final String reasonCode;
    private final String strategyName;

    public RefundResult(double amount, String reasonCode, String strategyName) {
        this.amount = amount;
        this.reasonCode = reasonCode;
        this.strategyName = strategyName;
    }

    public double getAmount() { return amount; }
    public String getReasonCode() { return reasonCode; }
    public String getStrategyName() { return strategyName; }
}
