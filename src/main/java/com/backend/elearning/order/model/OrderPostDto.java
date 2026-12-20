package com.backend.elearning.order.model;

import java.util.List;

public record OrderPostDto(
        String couponCode,
        List<OrderDetailPostDto> orderDetails
) {
}
