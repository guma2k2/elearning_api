package com.backend.elearning.payment.api;

public record PaymentCompletedEvent(
        Long orderId,
        String studentEmail,
        long amount
) {
}
