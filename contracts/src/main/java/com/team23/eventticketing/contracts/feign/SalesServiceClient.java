package com.team23.eventticketing.contracts.feign;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import java.math.BigDecimal;

@FeignClient(name = "sales-service", url = "${feign.sales-service.url}")
public interface SalesServiceClient {

    @GetMapping("/api/sales/user/{userId}/total")
    BigDecimal getUserSalesTotal(@PathVariable Long userId,
                                  @RequestParam String startDate,
                                  @RequestParam String endDate);
}
