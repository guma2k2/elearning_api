package com.backend.elearning.order.model;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OrderVM(
        UUID id,
        String student,
        String coupon,
        Instant createdAt,
        String status,
        EFailureCode failureCode,
        List<OrderDetailVM> orderDetails,
        Long totalPrice) {
    public static OrderVM fromModel(Order order, List<OrderDetailVM> orderDetails, Long total) {
        String student = order.getStudent().getEmail();
        String coupon = order.getCoupon() != null ? order.getCoupon().getCode() : "No coupon";
        return new OrderVM(
                order.getId(),
                student,
                coupon,
                order.getCreatedAt(),
                order.getStatus().toString(),
                order.getFailureCode(),
                orderDetails,
                total);
    }
}
