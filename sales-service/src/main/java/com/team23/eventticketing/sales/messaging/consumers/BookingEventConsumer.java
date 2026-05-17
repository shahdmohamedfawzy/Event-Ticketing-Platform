package com.team23.eventticketing.sales.messaging.consumers;
import com.team23.eventticketing.contracts.dto.UserDTO;
import com.team23.eventticketing.contracts.events.BookingCancelledEvent;
import com.team23.eventticketing.contracts.events.BookingCompletedEvent;
import com.team23.eventticketing.contracts.events.PaymentInitiatedEvent;
import com.team23.eventticketing.contracts.events.PaymentRefundedEvent;
import com.team23.eventticketing.contracts.feign.UserServiceClient;
import com.team23.eventticketing.sales.messaging.config.RabbitMQConfig;
import com.team23.eventticketing.sales.messaging.publishers.PaymentEventPublisher;
import com.team23.eventticketing.sales.model.PaymentMethod;
import com.team23.eventticketing.sales.model.ProcessedEvent;
import com.team23.eventticketing.sales.model.SaleStatus;
import com.team23.eventticketing.sales.model.TicketSale;
import com.team23.eventticketing.sales.repository.ProcessedEventRepository;
import com.team23.eventticketing.sales.repository.TicketSaleRepository;
import com.team23.eventticketing.sales.observer.MongoEventLogger;
import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@Component
public class BookingEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(BookingEventConsumer.class);

    private final ProcessedEventRepository processedEventRepository;
    private final TicketSaleRepository ticketSaleRepository;
    private final PaymentEventPublisher paymentEventPublisher;
    private final UserServiceClient userServiceClient;
    private final MongoEventLogger mongoEventLogger;

    public BookingEventConsumer(
            ProcessedEventRepository processedEventRepository,
            TicketSaleRepository ticketSaleRepository,
            PaymentEventPublisher paymentEventPublisher,
            MongoEventLogger mongoEventLogger,
            UserServiceClient userServiceClient) {
        this.processedEventRepository = processedEventRepository;
        this.ticketSaleRepository = ticketSaleRepository;
        this.paymentEventPublisher = paymentEventPublisher;
        this.mongoEventLogger = mongoEventLogger;
        this.userServiceClient = userServiceClient;
    }

    @RabbitListener(queues = RabbitMQConfig.PAYMENT_SAGA_QUEUE)
    @Transactional
    public void handleBookingEvent(
            Map<String, Object> payload,
            @Header(AmqpHeaders.RECEIVED_ROUTING_KEY) String routingKey,
            @Header(value = "X-Correlation-ID", required = false) String correlationId) {

        if (RabbitMQConfig.BOOKING_COMPLETED_KEY.equals(routingKey)) {
            BookingCompletedEvent event = new BookingCompletedEvent(
                    toLong(payload.get("bookingId")),
                    toLong(payload.get("userId")),
                    toLong(payload.get("eventId")),
                    payload.get("totalAmount") instanceof Number n ? java.math.BigDecimal.valueOf(n.doubleValue()) : java.math.BigDecimal.ZERO
            );

            processBookingCompleted(event, routingKey, correlationId);
            return;
        }

        if (RabbitMQConfig.BOOKING_CANCELLED_KEY.equals(routingKey)) {
            BookingCancelledEvent event = new BookingCancelledEvent(
                    toLong(payload.get("bookingId")),
                    toLong(payload.get("userId")),
                    toLong(payload.get("eventId")),
                    String.valueOf(payload.getOrDefault("reason", "booking cancelled"))
            );

            processBookingCancelled(event, routingKey, correlationId);
            return;
        }

        log.warn("Ignoring unsupported booking event routingKey={} payload={}", routingKey, payload);
    }

    private void processBookingCompleted(
            BookingCompletedEvent event,
            String routingKey,
            String correlationId) {

        MDC.put("correlationId", correlationId != null ? correlationId : "none");
        MDC.put("routingKey", routingKey);
        MDC.put("saleId", "pending");
        MDC.put("bookingId", String.valueOf(event.bookingId()));
        MDC.put("userId", String.valueOf(event.userId()));

        try {
            String idempotencyKey = "booking.completed:" + event.bookingId();

            if (processedEventRepository.existsByEventId(idempotencyKey)) {
                log.info("Skipping duplicate booking.completed bookingId={}", event.bookingId());
                return;
            }

            Optional<TicketSale> existingSale = ticketSaleRepository.findByBookingId(event.bookingId());
            if (existingSale.isPresent()) {
                log.info("TicketSale already exists for bookingId={}, skipping duplicate create", event.bookingId());
                processedEventRepository.save(new ProcessedEvent(idempotencyKey));
                return;
            }

            try {
                UserDTO user = userServiceClient.getUser(event.userId());
                log.info("Feign call success user-service userId={} name={}", user.getId(), user.getName());
            } catch (FeignException.NotFound e) {
                log.warn("Feign call user-service returned 404 for userId={}, proceeding", event.userId());
            } catch (FeignException e) {
                log.warn("Feign call user-service failed for userId={}: {}", event.userId(), e.getMessage());
            }

            BigDecimal amount = event.totalAmount() != null
                    ? event.totalAmount()
                    : BigDecimal.ZERO;

            TicketSale sale = new TicketSale();
            sale.setBookingId(event.bookingId());
            sale.setUserId(event.userId());
            sale.setAmount(amount);
            sale.setStatus(SaleStatus.PAYMENT_PENDING);
            sale.setMethod(PaymentMethod.CREDIT_CARD);

            Map<String, Object> details = new HashMap<>();
            details.put("source", "booking.completed");
            details.put("bookingId", event.bookingId());
            details.put("createdBySaga", true);
            details.put("createdAt", LocalDateTime.now().toString());
            sale.setTransactionDetails(details);

            TicketSale saved = ticketSaleRepository.save(sale);

            Map<String, Object> createdPayload = new HashMap<>();
            createdPayload.put("saleId", saved.getId());
            createdPayload.put("bookingId", saved.getBookingId());
            createdPayload.put("userId", saved.getUserId());
            createdPayload.put("amount", saved.getAmount());
            createdPayload.put("status", saved.getStatus().name());

            mongoEventLogger.onEvent("CREATED", createdPayload);
            MDC.put("saleId", String.valueOf(saved.getId()));

            processedEventRepository.save(new ProcessedEvent(idempotencyKey));

            paymentEventPublisher.publishPaymentInitiated(
                    new PaymentInitiatedEvent(saved.getId(), event.bookingId(), amount)
            );

            log.info("Processed booking.completed saleId={} bookingId={} amount={}",
                    saved.getId(), event.bookingId(), amount);

        } catch (Exception e) {
            log.error("Failed to process booking.completed bookingId={}: {}",
                    event.bookingId(), e.getMessage(), e);
            throw e;
        } finally {
            MDC.clear();
        }
    }

    private void processBookingCancelled(
            BookingCancelledEvent event,
            String routingKey,
            String correlationId) {

        MDC.put("correlationId", correlationId != null ? correlationId : "none");
        MDC.put("routingKey", routingKey);
        MDC.put("bookingId", String.valueOf(event.bookingId()));
        MDC.put("userId", String.valueOf(event.userId()));

        try {
            String idempotencyKey = "booking.cancelled:" + event.bookingId();

            if (processedEventRepository.existsByEventId(idempotencyKey)) {
                log.info("Skipping duplicate booking.cancelled bookingId={}", event.bookingId());
                return;
            }

            Optional<TicketSale> saleOpt = ticketSaleRepository.findByBookingId(event.bookingId());

            if (saleOpt.isEmpty()) {
                log.info("No TicketSale found for bookingId={}, nothing to refund", event.bookingId());
                processedEventRepository.save(new ProcessedEvent(idempotencyKey));
                return;
            }

            TicketSale sale = saleOpt.get();
            MDC.put("saleId", String.valueOf(sale.getId()));

            if (sale.getStatus() != SaleStatus.PAYMENT_PENDING && sale.getStatus() != SaleStatus.PAID) {
                log.info("TicketSale saleId={} status={} is not refundable, skipping",
                        sale.getId(), sale.getStatus());
                processedEventRepository.save(new ProcessedEvent(idempotencyKey));
                return;
            }

            BigDecimal refundAmount = sale.getAmount() != null
                    ? sale.getAmount()
                    : BigDecimal.ZERO;

            Map<String, Object> details = sale.getTransactionDetails() != null
                    ? new HashMap<>(sale.getTransactionDetails())
                    : new HashMap<>();

            details.put("refundReason", event.reason());
            details.put("refundAmount", refundAmount);
            details.put("refundedAt", LocalDateTime.now().toString());
            details.put("source", "booking.cancelled");

            sale.setStatus(SaleStatus.REFUNDED);
            sale.setTransactionDetails(details);
            ticketSaleRepository.save(sale);

            Map<String, Object> refundedPayload = new HashMap<>();
            refundedPayload.put("saleId", sale.getId());
            refundedPayload.put("bookingId", sale.getBookingId());
            refundedPayload.put("userId", sale.getUserId());
            refundedPayload.put("amount", sale.getAmount());
            refundedPayload.put("refundAmount", refundAmount);
            refundedPayload.put("reason", event.reason());
            refundedPayload.put("status", sale.getStatus().name());

            mongoEventLogger.onEvent("REFUNDED", refundedPayload);
            processedEventRepository.save(new ProcessedEvent(idempotencyKey));

            paymentEventPublisher.publishPaymentRefunded(
                    new PaymentRefundedEvent(sale.getId(), event.bookingId(), refundAmount)
            );

            log.info("Processed booking.cancelled saleId={} bookingId={} refundAmount={}",
                    sale.getId(), event.bookingId(), refundAmount);

        } catch (Exception e) {
            log.error("Failed to process booking.cancelled bookingId={}: {}",
                    event.bookingId(), e.getMessage(), e);
            throw e;
        } finally {
            MDC.clear();
        }
    }

    private Long toLong(Object value) {
        if (value == null) {
            throw new IllegalArgumentException("Required numeric value is missing");
        }

        if (value instanceof Number number) {
            return number.longValue();
        }

        return Long.valueOf(value.toString());
    }

    private Double toDouble(Object value) {
        if (value == null) {
            return 0.0;
        }

        if (value instanceof Number number) {
            return number.doubleValue();
        }

        return Double.valueOf(value.toString());
    }
}


