package com.backend.elearning.order.model;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record OrderPostDto(
        String couponCode,

        @NotEmpty(message = "order_details must not be empty")
        List<@NotNull(message = "order_details must not contain null") @Valid OrderDetailPostDto> orderDetails) {}
