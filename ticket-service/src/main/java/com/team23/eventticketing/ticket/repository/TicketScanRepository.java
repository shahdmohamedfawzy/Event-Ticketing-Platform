package com.team23.eventticketing.ticket.repository;

import com.team23.eventticketing.ticket.model.TicketScanEvent;
import com.team23.eventticketing.ticket.model.TicketScanEventKey;
import org.springframework.data.cassandra.repository.CassandraRepository;
import org.springframework.data.cassandra.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface TicketScanRepository extends CassandraRepository<TicketScanEvent, TicketScanEventKey> {

    @Query("SELECT * FROM ticket_scan_events WHERE ticket_id = ?0")
    List<TicketScanEvent> findByKeyTicketId(Long ticketId);

    @Query("SELECT * FROM ticket_scan_events WHERE ticket_id = ?0 AND timestamp >= ?1 AND timestamp <= ?2")
    List<TicketScanEvent> findByKeyTicketIdAndTimestampBetween(Long ticketId, Instant startTime, Instant endTime);
}
