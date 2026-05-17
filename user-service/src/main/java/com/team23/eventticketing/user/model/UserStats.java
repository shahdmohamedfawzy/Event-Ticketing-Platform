package com.team23.eventticketing.user.model;

import jakarta.persistence.*;

import java.math.BigDecimal;

@Entity
@Table(name = "user_stats")
public class UserStats {

    @Id
    private Long userId;

    @Column(nullable = false)
    private Long completedBookings = 0L;

    @Column(nullable = false)
    private Long cancelledBookings = 0L;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal totalSpent = BigDecimal.ZERO;

    public UserStats() {}

    public UserStats(Long userId) {
        this.userId = userId;
        this.completedBookings = 0L;
        this.cancelledBookings = 0L;
        this.totalSpent = BigDecimal.ZERO;
    }

    public Long getUserId() {
        return userId;
    }

    public Long getCompletedBookings() {
        return completedBookings;
    }

    public Long getCancelledBookings() {
        return cancelledBookings;
    }

    public BigDecimal getTotalSpent() {
        return totalSpent;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public void setCompletedBookings(Long completedBookings) {
        this.completedBookings = completedBookings;
    }

    public void setCancelledBookings(Long cancelledBookings) {
        this.cancelledBookings = cancelledBookings;
    }

    public void setTotalSpent(BigDecimal totalSpent) {
        this.totalSpent = totalSpent;
    }
}