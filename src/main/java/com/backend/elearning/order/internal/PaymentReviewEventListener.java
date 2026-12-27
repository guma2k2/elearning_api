package com.backend.elearning.order.internal;

import com.backend.elearning.order.model.EFailureCode;
import com.backend.elearning.order.model.EOrderStatus;
import com.backend.elearning.order.model.Order;
import com.backend.elearning.payment.api.PaymentReviewEvent;
import com.backend.elearning.payment.service.PaymentService;
import java.util.List;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class PaymentReviewEventListener {

    private static final String REASON = "Payment review";

    OrderLock orderLock;
    PaymentService paymentService;

    @ApplicationModuleListener
    public void on(PaymentReviewEvent event) {
        Order order = orderLock.findForUpdate(event.orderId());
        // Events can arrive late or in another order, so the payment tells what is true now.
        if (order.getStatus() == EOrderStatus.SUCCESS
                || !paymentService
                        .findPaidOrderIdsForUpdate(List.of(event.orderId()))
                        .isEmpty()) {
            return;
        }
        // A reason from before, such as the note of an admin who cancelled the order, is kept.
        if (order.getStatus() == EOrderStatus.PENDING) {
            order.setStatus(EOrderStatus.FAILURE);
            order.setReasonFailed(REASON);
        }
        order.setFailureCode(
                paymentService.isUnderReview(event.orderId())
                        ? EFailureCode.UNDER_REVIEW
                        : EFailureCode.PAYMENT_FAILED);
    }
}
