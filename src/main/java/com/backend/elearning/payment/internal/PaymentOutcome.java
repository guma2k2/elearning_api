package com.backend.elearning.payment.internal;

import com.backend.elearning.payment.api.PaymentCompletedEvent;
import com.backend.elearning.payment.api.PaymentReviewEvent;
import com.backend.elearning.payment.model.EPaymentMethod;
import com.backend.elearning.payment.model.EPaymentStatus;
import com.backend.elearning.payment.model.EReviewReason;
import com.backend.elearning.payment.model.ETransactionReason;
import com.backend.elearning.payment.model.ETransactionStatus;
import com.backend.elearning.payment.model.Payment;
import java.time.LocalDateTime;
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
        transactionRepository.settleMismatched(
                payment.getId(), ETransactionStatus.UNMATCHED, ETransactionReason.ALREADY_PAID);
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
    }
}
