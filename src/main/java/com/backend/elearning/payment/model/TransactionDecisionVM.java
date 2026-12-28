package com.backend.elearning.payment.model;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/** The order is only needed to assign the money. */
public record TransactionDecisionVM(
        @NotNull(message = "{validation.decision.required}") ETransactionDecision decision, UUID orderId) {}
