package com.backend.elearning.payment.model;

public record PaymentRequestVM(
        int amount,
        String bankCode,
        Long orderId
) {
}
