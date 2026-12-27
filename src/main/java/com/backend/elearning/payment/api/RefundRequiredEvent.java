package com.backend.elearning.payment.api;

import java.util.UUID;

/** Part or all of a payment has to be paid back. Can be published again for the same payment. */
public record RefundRequiredEvent(UUID paymentId, UUID orderId, long amount) {}
