package com.backend.elearning.order.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.order.model.EOrderStatus;
import com.backend.elearning.order.model.Order;
import com.backend.elearning.order.model.OrderDetail;
import com.backend.elearning.order.internal.OrderDetailRepository;
import com.backend.elearning.order.internal.OrderRepository;
import com.backend.elearning.order.api.OrderCompletedEvent;
import com.backend.elearning.payment.api.PaymentCompletedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class PaymentCompletedEventListener {

    private final OrderRepository orderRepository;
    private final OrderDetailRepository orderDetailRepository;
    private final ApplicationEventPublisher eventPublisher;

    @ApplicationModuleListener
    public void on(PaymentCompletedEvent event) {
        Order order = orderRepository.findById(event.orderId())
                .orElseThrow(() -> new ApplicationException(ErrorCode.ORDER_NOT_FOUND, event.orderId()));
        order.setStatus(EOrderStatus.SUCCESS);
        orderRepository.save(order);

        List<Long> courseIds = orderDetailRepository.findByOrderId(order.getId()).stream()
                .map(OrderDetail::getCourse)
                .map(course -> course.getId())
                .toList();

        eventPublisher.publishEvent(new OrderCompletedEvent(order.getId(), event.studentEmail(), courseIds));
    }
}
