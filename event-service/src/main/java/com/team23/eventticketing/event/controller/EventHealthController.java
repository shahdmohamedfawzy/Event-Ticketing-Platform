package com.team23.eventticketing.event.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/events")
public class EventHealthController {

    @GetMapping("/health")
    public String health() {
        return "OK";
    }
}