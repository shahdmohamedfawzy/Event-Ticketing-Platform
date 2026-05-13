package com.team23.eventticketing.user.messaging;

import com.team23.eventticketing.contracts.events.UserDeactivatedEvent;
import com.team23.eventticketing.contracts.events.UserRegisteredEvent;
import com.team23.eventticketing.user.messaging.config.RabbitMQConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

@Component
public class UserEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(UserEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;

    public UserEventPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void publishUserRegistered(UserRegisteredEvent event) {
        rabbitTemplate.convertAndSend(
                RabbitMQConfig.USER_EXCHANGE,
                RabbitMQConfig.USER_REGISTERED_KEY,
                event
        );

        log.info(
                "Published user.registered event for userId={}",
                event.userId()
        );
    }

    public void publishUserDeactivated(UserDeactivatedEvent event) {
        rabbitTemplate.convertAndSend(
                RabbitMQConfig.USER_EXCHANGE,
                RabbitMQConfig.USER_DEACTIVATED_KEY,
                event
        );

        log.info(
                "Published user.deactivated event for userId={}",
                event.userId()
        );
    }
}