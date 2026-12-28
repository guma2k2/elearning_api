package com.backend.elearning.notification.model;

import jakarta.validation.constraints.NotNull;

/** Where the notifications of one type are sent. */
public record NotificationChannels(
        @NotNull(message = "{validation.email.not_null}") Boolean email,
        @NotNull(message = "{validation.realtime.not_null}") Boolean realtime) {}
