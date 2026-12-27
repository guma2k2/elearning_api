package com.backend.elearning.notification.model;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/** The channels of every type. Stored in this form, and used as request and response. */
public record NotificationSettings(
        @Valid @NotNull(message = "purchase_completed must not be null")
        NotificationChannels purchaseCompleted,

        @Valid @NotNull(message = "new_question must not be null")
        NotificationChannels newQuestion,

        @Valid @NotNull(message = "new_answer must not be null")
        NotificationChannels newAnswer,

        @Valid @NotNull(message = "course_reviewed must not be null")
        NotificationChannels courseReviewed,

        @Valid @NotNull(message = "payment_action_required must not be null")
        NotificationChannels paymentActionRequired) {

    private static final NotificationChannels ALL = new NotificationChannels(true, true);

    public static final NotificationSettings DEFAULT = new NotificationSettings(ALL, ALL, ALL, ALL, ALL);

    public NotificationChannels channelsOf(NotificationType type) {
        return switch (type) {
            case PURCHASE_COMPLETED -> purchaseCompleted;
            case NEW_QUESTION -> newQuestion;
            case NEW_ANSWER -> newAnswer;
            case COURSE_REVIEWED -> courseReviewed;
            case PAYMENT_ACTION_REQUIRED -> paymentActionRequired;
        };
    }
}
