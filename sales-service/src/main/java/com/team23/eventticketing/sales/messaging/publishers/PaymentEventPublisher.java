package com.team23.eventticketing.sales.messaging.publishers;

import com.team23.eventticketing.contracts.events.PaymentCompletedEvent;
import com.team23.eventticketing.contracts.events.PaymentFailedEvent;
import com.team23.eventticketing.contracts.events.PaymentInitiatedEvent;
import com.team23.eventticketing.contracts.events.PaymentRefundedEvent;
import com.team23.eventticketing.sales.messaging.config.RabbitMQConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

@Component
public class PaymentEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(PaymentEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;

    public PaymentEventPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void publishPaymentInitiated(PaymentInitiatedEvent event) {
        rabbitTemplate.convertAndSend(
                RabbitMQConfig.PAYMENT_EXCHANGE,
                RabbitMQConfig.PAYMENT_INITIATED_KEY,
                event
        );
        log.info("Published {} for saleId={} bookingId={}",
                RabbitMQConfig.PAYMENT_INITIATED_KEY, event.saleId(), event.bookingId());
    }

    public void publishPaymentCompleted(PaymentCompletedEvent event) {
        rabbitTemplate.convertAndSend(
                RabbitMQConfig.PAYMENT_EXCHANGE,
                RabbitMQConfig.PAYMENT_COMPLETED_KEY,
                event
        );
        log.info("Published {} for saleId={} bookingId={}",
                RabbitMQConfig.PAYMENT_COMPLETED_KEY, event.saleId(), event.bookingId());
    }

    public void publishPaymentFailed(PaymentFailedEvent event) {
        rabbitTemplate.convertAndSend(
                RabbitMQConfig.PAYMENT_EXCHANGE,
                RabbitMQConfig.PAYMENT_FAILED_KEY,
                event
        );
        log.info("Published {} for saleId={} bookingId={}",
                RabbitMQConfig.PAYMENT_FAILED_KEY, event.saleId(), event.bookingId());
    }

    public void publishPaymentRefunded(PaymentRefundedEvent event) {
        rabbitTemplate.convertAndSend(
                RabbitMQConfig.PAYMENT_EXCHANGE,
                RabbitMQConfig.PAYMENT_REFUNDED_KEY,
                event
        );
        log.info("Published {} for saleId={} bookingId={}",
                RabbitMQConfig.PAYMENT_REFUNDED_KEY, event.saleId(), event.bookingId());
    }
}
