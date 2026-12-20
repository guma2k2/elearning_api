package com.backend.elearning.order.model;

import java.time.LocalDateTime;

public record PromotionPostVM (
        String name,
        int discountPercent,
        String startTime,
        String endTime
) {
}
