package com.backend.elearning.payment.internal;

import com.backend.elearning.payment.api.PaymentCompletedEvent;
import com.backend.elearning.payment.api.PaymentReviewEvent;
import com.backend.elearning.payment.api.PaymentReviewStartedEvent;
import com.backend.elearning.payment.api.TransactionUnmatchedEvent;
import com.backend.elearning.payment.model.EPaymentMethod;
import com.backend.elearning.payment.model.EPaymentStatus;
import com.backend.elearning.payment.model.EReviewReason;
import com.backend.elearning.payment.model.ETransactionReason;
import com.backend.elearning.payment.model.ETransactionStatus;
import com.backend.elearning.payment.model.Payment;
import com.backend.elearning.payment.model.PaymentTransaction;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/** Ends a payment in the same way for every gateway. The payment has to be locked. */
@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class PaymentOutcome {

    PaymentTransactionRepository transactionRepository;
    ApplicationEventPublisher eventPublisher;

    public void complete(Payment payment, EPaymentMethod method, LocalDateTime payDate) {
        payment.setStatus(EPaymentStatus.COMPLETED);
        payment.setMethod(method);
        payment.setPayDate(payDate);
        // Other money paid the order, so earlier transfers with a wrong amount are extra.
        transactionRepository
                .findByPaymentIdAndStatus(payment.getId(), ETransactionStatus.MISMATCHED)
                .forEach(transaction -> leaveToAdmin(transaction, ETransactionReason.ALREADY_PAID));
        eventPublisher.publishEvent(new PaymentCompletedEvent(payment.getOrderId(), payment.getAmount()));
    }

    /** Also opens a closed review again. A review that is still open keeps its first reason. */
    public void startReview(Payment payment, EReviewReason reason) {
        if (payment.isUnderReview()) {
            return;
        }
        payment.setStatus(EPaymentStatus.FAILED);
        payment.setReviewReason(reason);
        payment.setReviewedAt(null);
        payment.setReviewedBy(null);
        eventPublisher.publishEvent(new PaymentReviewEvent(payment.getOrderId()));
        eventPublisher.publishEvent(new PaymentReviewStartedEvent(
                UUID.randomUUID(), payment.getId(), payment.getOrderId(), payment.getAmount()));
    }

    public void leaveToAdmin(PaymentTransaction transaction, ETransactionReason reason) {
        transaction.leaveToAdmin(reason);
        publishUnmatched(transaction.getId(), transaction);
    }

    /** The id is given separately, because an inserted transaction does not get it. */
    public void publishUnmatched(Long transactionId, PaymentTransaction transaction) {
        Payment payment = transaction.getPayment();
        eventPublisher.publishEvent(new TransactionUnmatchedEvent(
                transactionId,
                transaction.getReason(),
                payment == null ? null : payment.getId(),
                payment == null ? null : payment.getOrderId(),
                transaction.getAmount()));
    }
}
