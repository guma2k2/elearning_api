package com.backend.elearning.order.model;

import com.backend.elearning.common.util.DateTimeUtils;
import java.util.List;
import java.util.UUID;

public record OrderVM(
        UUID id,
        String student,
        String coupon,
        String createdAt,
        String status,
        EFailureCode failureCode,
        List<OrderDetailVM> orderDetails,
        Long totalPrice) {
    public static OrderVM fromModel(Order order, List<OrderDetailVM> orderDetails, Long total) {
        String student = order.getStudent().getEmail();
        String coupon = order.getCoupon() != null ? order.getCoupon().getCode() : "No coupon";
        String createdAt =
                order.getCreatedAt() != null ? DateTimeUtils.convertLocalDateTimeToString(order.getCreatedAt()) : "";
        return new OrderVM(
                order.getId(),
                student,
                coupon,
                createdAt,
                order.getStatus().toString(),
                order.getFailureCode(),
                orderDetails,
                total);
    }
}
