package com.team23.eventticketing.contracts.events;
public record UserRegisteredEvent(Long userId, String email, String role) {}
