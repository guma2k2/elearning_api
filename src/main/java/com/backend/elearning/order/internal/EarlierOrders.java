package com.backend.elearning.order.internal;

import com.backend.elearning.order.model.EOrderStatus;
import com.backend.elearning.order.model.Order;
import com.backend.elearning.order.model.OrderDetail;
import com.backend.elearning.payment.service.PaymentService;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Handles a student's other orders for the same courses. The caller must have locked the student. */
@Component
@RequiredArgsConstructor
public class EarlierOrders {

    private static final String REPLACED_REASON = "Replaced by order %s";

    private final PaymentService paymentService;

    /** Returns the details whose order is paid, even if that payment is not fully handled yet. */
    public List<OrderDetail> findPaid(List<OrderDetail> details) {
        Set<Long> paidOrderIds = paymentService.findPaidOrderIdsForUpdate(
                details.stream().map(detail -> detail.getOrder().getId()).collect(Collectors.toSet()));
        return details.stream()
                .filter(detail -> paidOrderIds.contains(detail.getOrder().getId()))
                .toList();
    }

    public void cancelUnpaid(List<OrderDetail> details, Long replacedBy) {
        List<Order> unpaidOrders = details.stream()
                .map(OrderDetail::getOrder)
                .filter(order -> order.getStatus() == EOrderStatus.PENDING)
                .distinct()
                .toList();
        unpaidOrders.forEach(order -> {
            order.setStatus(EOrderStatus.FAILURE);
            order.setReasonFailed(REPLACED_REASON.formatted(replacedBy));
        });
        paymentService.cancelPendingPayments(
                unpaidOrders.stream().map(Order::getId).toList());
    }
}
