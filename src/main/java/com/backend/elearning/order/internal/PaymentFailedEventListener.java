package com.backend.elearning.order.internal;

import com.backend.elearning.order.model.EFailureCode;
import com.backend.elearning.order.model.EOrderStatus;
import com.backend.elearning.order.model.Order;
import com.backend.elearning.payment.api.PaymentFailedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PaymentFailedEventListener {

    private static final String REASON = "Transaction unsuccessful";

    private final OrderLock orderLock;

    @ApplicationModuleListener
    public void on(PaymentFailedEvent event) {
        Order order = orderLock.findForUpdate(event.orderId());
        if (order.getStatus() == EOrderStatus.PENDING) {
            order.setStatus(EOrderStatus.FAILURE);
            order.setReasonFailed(REASON);
            order.setFailureCode(EFailureCode.PAYMENT_FAILED);
        }
    }
}
