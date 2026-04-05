package com.team23.eventticketing.ticket.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class TicketHealthController {

    @GetMapping("/api/tickets/health")
    public String healthCheck() {
        return "OK";
    }
}
