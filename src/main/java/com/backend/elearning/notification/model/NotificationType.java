package com.backend.elearning.notification.model;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@Getter
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public enum NotificationType {
    PURCHASE_COMPLETED(NotificationData.Purchase.class),
    NEW_QUESTION(NotificationData.Post.class),
    NEW_ANSWER(NotificationData.Post.class),
    COURSE_REVIEWED(NotificationData.CourseReview.class),
    PAYMENT_ACTION_REQUIRED(NotificationData.PaymentAction.class);

    Class<? extends NotificationData> dataType;
}
