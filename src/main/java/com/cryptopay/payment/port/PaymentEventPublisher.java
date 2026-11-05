package com.cryptopay.payment.port;

/**
 * Delivers a finished-payment event to the outside world. Today: HTTP callback to the merchant.
 * Tomorrow: a Kafka/RabbitMQ publisher is just another implementation; the use cases stay the same.
 */
public interface PaymentEventPublisher {

    /** @throws EventDeliveryException if delivery failed and should be retried later */
    void publish(OutboxMessage message);
}
