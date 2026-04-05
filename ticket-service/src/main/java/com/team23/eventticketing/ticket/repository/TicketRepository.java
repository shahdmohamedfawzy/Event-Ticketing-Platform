package com.team23.eventticketing.ticket.repository;

import com.team23.eventticketing.ticket.model.Ticket;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketRepository extends JpaRepository<Ticket, Long> {
}
