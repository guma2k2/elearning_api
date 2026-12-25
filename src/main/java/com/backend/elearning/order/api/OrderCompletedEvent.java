package com.backend.elearning.order.api;

import java.util.List;

public record OrderCompletedEvent(Long orderId, Long studentId, List<Long> courseIds) {}
