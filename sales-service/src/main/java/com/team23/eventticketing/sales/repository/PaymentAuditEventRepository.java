package com.team23.eventticketing.sales.repository;

import com.team23.eventticketing.sales.observer.PaymentAuditEvent;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.util.List;

public interface PaymentAuditEventRepository extends MongoRepository<PaymentAuditEvent, String> {

    @Query(value = "{ 'saleId': ?0, 'action': { $ne: 'ANALYTICS_VIEWED' } }",
            sort  = "{ 'timestamp': 1 }")
    List<PaymentAuditEvent> findBySaleIdExcludingAnalytics(Long saleId);
}
