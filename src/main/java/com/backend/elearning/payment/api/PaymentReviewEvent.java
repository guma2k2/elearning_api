package com.backend.elearning.payment.api;

import java.util.UUID;

/** A payment was put on the review list, or an admin closed its review. The listener reads which one it is now. */
public record PaymentReviewEvent(UUID orderId) {}
