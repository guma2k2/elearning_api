package com.backend.elearning.notification.internal;

import com.backend.elearning.identity.model.AccountType;
import com.backend.elearning.payment.model.ETransactionReason;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** Names what happened. Handling the same event again gives the same key. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class NotificationEventKey {

    public static String order(UUID orderId) {
        return "order:" + orderId;
    }

    public static String question(Long questionId) {
        return "question:" + questionId;
    }

    public static String answer(AccountType authorType, Long answerId) {
        return switch (authorType) {
            case STUDENT -> "student-answer:" + answerId;
            case STAFF -> "user-answer:" + answerId;
        };
    }

    public static String courseReview(UUID reviewId) {
        return "course-review:" + reviewId;
    }

    public static String refund(UUID paymentId) {
        return "refund:" + paymentId;
    }

    public static String paymentReview(UUID reviewId) {
        return "payment-review:" + reviewId;
    }

    /** The same transaction can come back to the admins for another reason. */
    public static String transaction(Long transactionId, ETransactionReason reason) {
        return "transaction:" + transactionId + ":" + reason;
    }
}
