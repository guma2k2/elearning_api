package com.backend.elearning.payment.api;

import com.backend.elearning.payment.model.ETransactionReason;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Money arrived that an admin has to handle. The payment and order are null when it matches none. */
public record TransactionUnmatchedEvent(
        Long transactionId,
        ETransactionReason reason,
        @Nullable UUID paymentId,
        @Nullable UUID orderId,
        long amount) {}
