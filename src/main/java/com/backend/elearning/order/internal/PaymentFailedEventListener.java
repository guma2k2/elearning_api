package com.backend.elearning.order.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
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

    private final OrderRepository orderRepository;

    @ApplicationModuleListener
    public void on(PaymentFailedEvent event) {
        Order order = orderRepository
                .findById(event.orderId())
                .orElseThrow(() -> new ApplicationException(ErrorCode.ORDER_NOT_FOUND, event.orderId()));
        if (order.getStatus() == EOrderStatus.PENDING) {
            order.setStatus(EOrderStatus.FAILURE);
            order.setReasonFailed(REASON);
            orderRepository.save(order);
        }
    }
}
