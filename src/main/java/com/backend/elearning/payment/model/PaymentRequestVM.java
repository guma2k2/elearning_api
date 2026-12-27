package com.backend.elearning.payment.model;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record PaymentRequestVM(String bankCode, @NotNull UUID orderId) {}
