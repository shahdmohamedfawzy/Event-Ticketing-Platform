package com.team23.eventticketing.ticket.repository;

import com.team23.eventticketing.ticket.model.TicketScanEvent;
import com.team23.eventticketing.ticket.model.TicketScanEventKey;
import org.springframework.data.cassandra.repository.CassandraRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CassandraTicketScanRepository extends CassandraRepository<TicketScanEvent, TicketScanEventKey> {
}
