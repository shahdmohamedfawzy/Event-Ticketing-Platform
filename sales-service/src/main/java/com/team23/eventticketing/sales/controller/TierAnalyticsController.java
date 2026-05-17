package com.team23.eventticketing.sales.controller;

import com.team23.eventticketing.sales.dto.TierRevenueDTO;
import com.team23.eventticketing.sales.service.TierAnalyticsService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/sales/analytics")
public class TierAnalyticsController {

    private final TierAnalyticsService tierAnalyticsService;

    public TierAnalyticsController(TierAnalyticsService tierAnalyticsService) {
        this.tierAnalyticsService = tierAnalyticsService;
    }

    @GetMapping("/tier")
    public ResponseEntity<List<TierRevenueDTO>> getTierRevenue(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {

        return ResponseEntity.ok(tierAnalyticsService.getTierRevenue(startDate, endDate));
    }
}
