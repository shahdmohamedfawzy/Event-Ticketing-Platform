package com.team23.eventticketing.sales.observer;

public interface TicketSaleSubject {
    void registerObserver(EntityObserver observer);
    void unregisterObserver(EntityObserver observer);
    void notifyObservers(String eventType, Object payload);
}
