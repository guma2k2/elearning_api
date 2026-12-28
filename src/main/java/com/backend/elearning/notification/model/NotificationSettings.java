package com.backend.elearning.notification.model;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/** The channels of every type. Stored in this form, and used as request and response. */
public record NotificationSettings(
        @Valid @NotNull(message = "{validation.purchase_completed.not_null}")
        NotificationChannels purchaseCompleted,

        @Valid @NotNull(message = "{validation.new_question.not_null}")
        NotificationChannels newQuestion,

        @Valid @NotNull(message = "{validation.new_answer.not_null}")
        NotificationChannels newAnswer,

        @Valid @NotNull(message = "{validation.course_reviewed.not_null}")
        NotificationChannels courseReviewed,

        @Valid @NotNull(message = "{validation.payment_action_required.not_null}")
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
