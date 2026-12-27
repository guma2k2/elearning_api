package com.backend.elearning.payment.api;

import java.util.UUID;

public record PaymentCompletedEvent(UUID orderId, long amount) {}
