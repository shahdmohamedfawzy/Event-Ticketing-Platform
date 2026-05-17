package com.team23.eventticketing.event.messaging.publishers;

import com.team23.eventticketing.contracts.events.EventRatedEvent;
import com.team23.eventticketing.contracts.events.EventStatusChangedEvent;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

@Component
public class EventEventPublisher {

    private final RabbitTemplate rabbitTemplate;

    public EventEventPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void publishStatusChanged(EventStatusChangedEvent event) {
        rabbitTemplate.convertAndSend("event.events", "event.status-changed", event);
    }

    public void publishEventRated(EventRatedEvent event) {
        rabbitTemplate.convertAndSend("event.events", "event.rated", event);
    }
}