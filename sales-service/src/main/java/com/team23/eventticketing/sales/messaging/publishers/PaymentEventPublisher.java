package com.team23.eventticketing.sales.messaging.publishers;

import com.team23.eventticketing.contracts.events.PaymentCompletedEvent;
import com.team23.eventticketing.contracts.events.PaymentFailedEvent;
import com.team23.eventticketing.contracts.events.PaymentInitiatedEvent;
import com.team23.eventticketing.contracts.events.PaymentRefundedEvent;
import com.team23.eventticketing.sales.messaging.config.RabbitMQConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

@Component
public class PaymentEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(PaymentEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;

    public PaymentEventPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    private void publish(String routingKey, Object event) {
        rabbitTemplate.convertAndSend(
                RabbitMQConfig.PAYMENT_EXCHANGE,
                routingKey,
                event,
                message -> {
                    String correlationId = MDC.get("correlationId");
                    if (correlationId != null && !correlationId.isBlank()) {
                        message.getMessageProperties().setHeader("X-Correlation-ID", correlationId);
                    }
                    return message;
                }
        );
    }

    public void publishPaymentInitiated(PaymentInitiatedEvent event) {
        publish(RabbitMQConfig.PAYMENT_INITIATED_KEY, event);
        log.info("Published {} for saleId={} bookingId={}",
                RabbitMQConfig.PAYMENT_INITIATED_KEY, event.saleId(), event.bookingId());
    }

    public void publishPaymentCompleted(PaymentCompletedEvent event) {
        publish(RabbitMQConfig.PAYMENT_COMPLETED_KEY, event);
        log.info("Published {} for saleId={} bookingId={}",
                RabbitMQConfig.PAYMENT_COMPLETED_KEY, event.saleId(), event.bookingId());
    }

    public void publishPaymentFailed(PaymentFailedEvent event) {
        publish(RabbitMQConfig.PAYMENT_FAILED_KEY, event);
        log.info("Published {} for saleId={} bookingId={}",
                RabbitMQConfig.PAYMENT_FAILED_KEY, event.saleId(), event.bookingId());
    }

    public void publishPaymentRefunded(PaymentRefundedEvent event) {
        publish(RabbitMQConfig.PAYMENT_REFUNDED_KEY, event);
        log.info("Published {} for saleId={} bookingId={}",
                RabbitMQConfig.PAYMENT_REFUNDED_KEY, event.saleId(), event.bookingId());
    }
}

