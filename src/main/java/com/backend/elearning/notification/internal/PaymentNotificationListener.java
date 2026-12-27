package com.backend.elearning.notification.internal;

import com.backend.elearning.identity.service.UserService;
import com.backend.elearning.notification.model.NotificationData;
import com.backend.elearning.notification.model.NotificationType;
import com.backend.elearning.notification.model.PaymentActionKind;
import com.backend.elearning.payment.api.PaymentReviewStartedEvent;
import com.backend.elearning.payment.api.RefundRequiredEvent;
import com.backend.elearning.payment.api.TransactionUnmatchedEvent;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;

/** Tells every active admin about money that one of them has to handle. */
@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class PaymentNotificationListener {

    UserService userService;
    NotificationRecorder notificationRecorder;

    @ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
    public void on(RefundRequiredEvent event) {
        record(
                NotificationEventKey.refund(event.paymentId()),
                new NotificationData.PaymentAction(
                        PaymentActionKind.REFUND, event.paymentId(), event.orderId(), null, event.amount()));
    }

    @ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
    public void on(PaymentReviewStartedEvent event) {
        record(
                NotificationEventKey.paymentReview(event.reviewId()),
                new NotificationData.PaymentAction(
                        PaymentActionKind.REVIEW, event.paymentId(), event.orderId(), null, event.amount()));
    }

    @ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
    public void on(TransactionUnmatchedEvent event) {
        record(
                NotificationEventKey.transaction(event.transactionId(), event.reason()),
                new NotificationData.PaymentAction(
                        PaymentActionKind.TRANSACTION,
                        event.paymentId(),
                        event.orderId(),
                        event.transactionId(),
                        event.amount()));
    }

    private void record(String eventKey, NotificationData data) {
        notificationRecorder.record(
                NotificationType.PAYMENT_ACTION_REQUIRED, eventKey, data, userService.findActiveAdmins());
    }
}
