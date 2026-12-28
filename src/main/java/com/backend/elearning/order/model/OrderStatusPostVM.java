package com.backend.elearning.order.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record OrderStatusPostVM(
        @NotNull(message = "{validation.status.required}") EOrderStatus status,

        @NotBlank(message = "{validation.reason.required}") @Size(max = 255, message = "{validation.reason.max_length}")
        String reason) {}
