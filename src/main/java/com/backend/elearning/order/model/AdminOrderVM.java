package com.backend.elearning.order.model;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** An order with the reason why it failed, which can be an internal note of an admin. */
public record AdminOrderVM(
        UUID id,
        String student,
        String coupon,
        Instant createdAt,
        String status,
        EFailureCode failureCode,
        String reasonFailed,
        List<OrderDetailVM> orderDetails,
        Long totalPrice) {

    public static AdminOrderVM from(OrderVM order, String reasonFailed) {
        return new AdminOrderVM(
                order.id(),
                order.student(),
                order.coupon(),
                order.createdAt(),
                order.status(),
                order.failureCode(),
                reasonFailed,
                order.orderDetails(),
                order.totalPrice());
    }
}
