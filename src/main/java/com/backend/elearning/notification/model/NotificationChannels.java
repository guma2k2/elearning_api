package com.backend.elearning.notification.model;

import jakarta.validation.constraints.NotNull;

/** Where the notifications of one type are sent. */
public record NotificationChannels(
        @NotNull(message = "email must not be null") Boolean email,
        @NotNull(message = "realtime must not be null") Boolean realtime) {}
