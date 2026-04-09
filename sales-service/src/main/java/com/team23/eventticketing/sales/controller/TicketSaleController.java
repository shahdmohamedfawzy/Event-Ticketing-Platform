package com.team23.eventticketing.sales.controller;

import com.team23.eventticketing.sales.model.TicketSale;
import com.team23.eventticketing.sales.service.TicketSaleService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/sales")
public class TicketSaleController {

    private final TicketSaleService ticketSaleService;

    public TicketSaleController(TicketSaleService ticketSaleService) {
        this.ticketSaleService = ticketSaleService;
    }

    @PostMapping
    public ResponseEntity<TicketSale> create(@RequestBody TicketSale ticketSale) {
        TicketSale created = ticketSaleService.create(ticketSale);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/{id}")
    public ResponseEntity<TicketSale> getById(@PathVariable Long id) {
        TicketSale ticketSale = ticketSaleService.getById(id);
        return ResponseEntity.ok(ticketSale);
    }

    @GetMapping
    public ResponseEntity<List<TicketSale>> getAll() {
        List<TicketSale> ticketSales = ticketSaleService.getAll();
        return ResponseEntity.ok(ticketSales);
    }

    @PutMapping("/{id}")
    public ResponseEntity<TicketSale> update(@PathVariable Long id, @RequestBody TicketSale ticketSale) {
        TicketSale updated = ticketSaleService.update(id, ticketSale);
        return ResponseEntity.ok(updated);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        ticketSaleService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{id}/refund")
    public ResponseEntity<TicketSale> refundSale(
            @PathVariable Long id,
            @RequestBody Map<String, String> body) {

        String reason = body.get("reason");
        TicketSale updated = ticketSaleService.refundSale(id, reason);
        return ResponseEntity.ok(updated);
    }
}
