package com.team23.eventticketing.ticket.observer;

public interface EntityObserver {
    void onEvent(String eventType, Object payload);
}
