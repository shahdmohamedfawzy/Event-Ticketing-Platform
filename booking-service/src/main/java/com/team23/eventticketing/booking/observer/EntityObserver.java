package com.team23.eventticketing.booking.observer;

public interface EntityObserver {
    void onEvent(String eventType, Object payload);
}
