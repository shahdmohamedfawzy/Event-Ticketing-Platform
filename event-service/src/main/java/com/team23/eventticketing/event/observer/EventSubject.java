package com.team23.eventticketing.event.observer;

import java.util.ArrayList;
import java.util.List;

public class EventSubject {
    private final List<EntityObserver> observers = new ArrayList<>();

    public void registerObserver(EntityObserver observer) {
        observers.add(observer);
    }

    public void unregisterObserver(EntityObserver observer) {
        observers.remove(observer);
    }

    public void notifyObservers(String eventType, Object payload) {
        for (EntityObserver observer : observers) {
            try {
                observer.onEvent(eventType, payload);
            } catch (Exception e) {
                // Log error but don't propagate - soft dependency
                System.err.println("Observer notification failed: " + e.getMessage());
            }
        }
    }
}