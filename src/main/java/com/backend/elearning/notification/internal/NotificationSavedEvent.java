package com.backend.elearning.notification.internal;

/** A notification was created, and still has to be sent through the channels that are on. */
public record NotificationSavedEvent(Long notificationId, boolean email, boolean realtime) {}
