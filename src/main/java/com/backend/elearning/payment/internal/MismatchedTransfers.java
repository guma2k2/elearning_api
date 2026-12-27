package com.backend.elearning.payment.internal;

import java.time.LocalDateTime;
import java.util.UUID;

/** The transfers of one payment with a wrong amount that no admin decided on yet. */
public record MismatchedTransfers(UUID paymentId, long amount, LocalDateTime firstReceivedAt) {}
