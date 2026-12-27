package com.backend.elearning.payment.model;

/** Response body defined by SePay's webhook contract, so it does not use ApiResponse. */
public record SePayWebhookResponse(boolean success) {}
