package com.backend.elearning.order.model;

public record OrderStatusPostVM (
        EOrderStatus status,
        String reason
) {
}
