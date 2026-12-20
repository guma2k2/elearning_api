package com.backend.elearning.order.api;

import java.util.List;

public record OrderCompletedEvent(
        Long orderId,
        String studentEmail,
        List<Long> courseIds
) {
}
