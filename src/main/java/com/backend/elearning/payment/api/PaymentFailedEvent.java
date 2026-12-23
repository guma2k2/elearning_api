package com.backend.elearning.payment.api;

public record PaymentFailedEvent(
        Long orderId
) {
}
