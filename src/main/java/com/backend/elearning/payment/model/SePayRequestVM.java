package com.backend.elearning.payment.model;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record SePayRequestVM(@NotNull UUID orderId) {}
