package com.backend.elearning.notification.model;

import java.time.LocalDateTime;

public record NotificationVM(
        Long id, NotificationType type, NotificationData data, boolean read, LocalDateTime createdAt) {}
