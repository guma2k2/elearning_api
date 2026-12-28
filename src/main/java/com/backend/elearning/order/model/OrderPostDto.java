package com.backend.elearning.order.model;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record OrderPostDto(
        String couponCode,

        @NotEmpty(message = "{validation.order_details.not_empty}")
        List<@NotNull(message = "{validation.order_details.no_null}") @Valid OrderDetailPostDto> orderDetails) {}
