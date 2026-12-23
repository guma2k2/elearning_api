package com.backend.elearning.payment.model;

import jakarta.validation.constraints.NotNull;

public record PaymentRequestVM(
        String bankCode,
        @NotNull Long orderId
) {
}
