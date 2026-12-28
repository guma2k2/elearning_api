package com.backend.elearning.notification.model;

import java.time.Instant;

public record NotificationVM(Long id, NotificationType type, NotificationData data, boolean read, Instant createdAt) {}
