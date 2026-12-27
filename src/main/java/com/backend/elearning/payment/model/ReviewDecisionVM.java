package com.backend.elearning.payment.model;

import jakarta.validation.constraints.NotNull;

public record ReviewDecisionVM(
        @NotNull(message = "decision is required") EReviewDecision decision) {}
