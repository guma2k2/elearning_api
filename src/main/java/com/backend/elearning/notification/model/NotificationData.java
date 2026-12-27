package com.backend.elearning.notification.model;

import com.backend.elearning.course.api.CourseReviewResult;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** The content of a notification from the time it was created. Stored in this form, and sent to clients. */
public sealed interface NotificationData {

    record Purchase(UUID orderId, List<PurchasedCourse> courses) implements NotificationData {}

    record PurchasedCourse(Long id, String title, String slug) {}

    /** A question or an answer. The excerpt is the start of what the actor wrote. */
    record Post(
            Long courseId,
            String courseTitle,
            String courseSlug,
            Long lectureId,
            String lectureTitle,
            Long questionId,
            String questionTitle,
            @Nullable String actorName,
            @Nullable String excerpt)
            implements NotificationData {}

    record CourseReview(
            Long courseId,
            String courseTitle,
            CourseReviewResult result,
            @Nullable String reason) implements NotificationData {}

    record PaymentAction(
            PaymentActionKind kind,
            @Nullable UUID paymentId,
            @Nullable UUID orderId,
            @Nullable Long transactionId,
            long amount)
            implements NotificationData {}
}
