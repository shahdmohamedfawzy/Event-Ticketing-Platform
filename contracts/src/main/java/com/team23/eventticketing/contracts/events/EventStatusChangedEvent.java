package com.team23.eventticketing.contracts.events;
public record EventStatusChangedEvent(Long eventId, String oldStatus, String newStatus) {}
