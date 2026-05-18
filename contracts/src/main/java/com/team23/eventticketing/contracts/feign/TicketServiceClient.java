package com.team23.eventticketing.contracts.feign;

import com.team23.eventticketing.contracts.dto.EventTicketSummaryDTO;
import com.team23.eventticketing.contracts.dto.UsedTicketCountDTO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "ticket-service", url = "${feign.ticket-service.url}")
public interface TicketServiceClient {

    @GetMapping("/api/tickets/event/{eventId}/summary")
    EventTicketSummaryDTO getEventTicketSummary(@PathVariable("eventId") Long eventId);

    // ticket-service returns {"usedCount": N} (TicketController.java:127-129),
    // so the client uses a DTO envelope rather than a bare int. SagaTriggerService
    // unwraps the int from the DTO.
    @GetMapping("/api/tickets/booking/{bookingId}/used-count")
    UsedTicketCountDTO getUsedTicketCount(@PathVariable("bookingId") Long bookingId);
}