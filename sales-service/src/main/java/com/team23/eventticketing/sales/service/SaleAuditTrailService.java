package com.team23.eventticketing.sales.service;

import com.team23.eventticketing.sales.adapter.MongoDocumentAdapter;
import com.team23.eventticketing.sales.config.CacheUtils;
import com.team23.eventticketing.sales.dto.SaleAuditTrailDTO;
import com.team23.eventticketing.sales.observer.PaymentAuditEvent;
import com.team23.eventticketing.sales.repository.TicketSaleRepository;
import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.BasicQuery;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class SaleAuditTrailService {

    private static final Logger log = LoggerFactory.getLogger(SaleAuditTrailService.class);
    private static final long TTL_SECONDS = 600;

    private final TicketSaleRepository ticketSaleRepository;
    private final MongoTemplate mongoTemplate;
    private final MongoDocumentAdapter adapter;
    private final CacheUtils cacheUtils;

    public SaleAuditTrailService(TicketSaleRepository ticketSaleRepository,
                                 MongoTemplate mongoTemplate,
                                 MongoDocumentAdapter adapter,
                                 CacheUtils cacheUtils) {
        this.ticketSaleRepository = ticketSaleRepository;
        this.mongoTemplate = mongoTemplate;
        this.adapter = adapter;
        this.cacheUtils = cacheUtils;
    }

    public SaleAuditTrailDTO getAuditTrail(Long saleId) {
        // 1. Verify sale exists in PG
        boolean exists = ticketSaleRepository.existsByIdNative(saleId);
        if (!exists) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "Ticket sale not found: " + saleId);
        }

        // 2. Cache key
        String cacheKey = "sales-service::S5-F11::" + saleId;

        // 3. Query MongoDB using raw filter to handle BSON Long
        List<PaymentAuditEvent> events = List.of();
        try {
            String queryJson = "{ $and: [ " +
                    "{ $or: [ { \"saleId\": " + saleId + " }, { \"saleId\": { $numberLong: \"" + saleId + "\" } } ] }, " +
                    "{ \"action\": { $ne: \"ANALYTICS_VIEWED\" } } " +
                    "] }";
            BasicQuery query = new BasicQuery(queryJson);
            query.with(Sort.by(Sort.Direction.ASC, "timestamp"));
            events = mongoTemplate.find(query, PaymentAuditEvent.class, "payment_audit_trail");
        } catch (Exception e) {
            log.warn("MongoDB query failed for saleId {}: {}", saleId, e.getMessage());
        }

        // 4. Map using Adapter
        List<SaleAuditTrailDTO.AuditEventDTO> eventDTOs = events.stream()
                .map(adapter::adapt)
                .toList();

        // 5. Build DTO with Builder
        SaleAuditTrailDTO result = SaleAuditTrailDTO.builder()
                .saleId(saleId)
                .events(eventDTOs)
                .build();

        // 6. Cache marker
        try {
            cacheUtils.put(cacheKey, "cached", TTL_SECONDS);
        } catch (Exception e) {
            log.warn("Cache put failed: {}", e.getMessage());
        }

        return result;
    }
}
