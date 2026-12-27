package com.backend.elearning.payment.api;

import java.util.UUID;

/** An admin has to check a payment. The review id is new each time, because a review can be opened again. */
public record PaymentReviewStartedEvent(UUID reviewId, UUID paymentId, UUID orderId, long amount) {}
