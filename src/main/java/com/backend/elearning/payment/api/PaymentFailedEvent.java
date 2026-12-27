package com.backend.elearning.payment.api;

import java.util.UUID;

public record PaymentFailedEvent(UUID orderId) {}
