package com.backend.elearning.order.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record OrderStatusPostVM(
        @NotNull(message = "status is required") EOrderStatus status,

        @NotBlank(message = "reason is required") @Size(max = 255, message = "reason must have at most 255 characters")
        String reason) {}
