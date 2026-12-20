package com.backend.elearning.order.api;

public record OrderCourseStatisticDto(
        String course,
        long quantity,
        long price
) {
}
