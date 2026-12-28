package com.backend.elearning.payment.model;

import jakarta.validation.constraints.NotNull;

public record ReviewDecisionVM(
        @NotNull(message = "{validation.decision.required}") EReviewDecision decision) {}
