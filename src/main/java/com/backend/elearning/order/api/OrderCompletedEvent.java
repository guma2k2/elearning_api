package com.backend.elearning.order.api;

import java.util.List;
import java.util.UUID;

public record OrderCompletedEvent(UUID orderId, Long studentId, List<Long> courseIds) {}
