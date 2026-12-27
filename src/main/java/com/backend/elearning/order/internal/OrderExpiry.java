package com.backend.elearning.order.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.service.StudentService;
import com.backend.elearning.order.model.EFailureCode;
import com.backend.elearning.order.model.EOrderStatus;
import com.backend.elearning.order.model.Order;
import com.backend.elearning.payment.service.PaymentService;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionOperations;

/** Closes orders that were not paid in time, which also releases their coupon. */
@Slf4j
@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class OrderExpiry {

    private static final String EXPIRED_REASON = "Expired";

    PaymentService paymentService;
    OrderRepository orderRepository;
    StudentService studentService;
    TransactionOperations transaction;

    @Scheduled(fixedDelayString = "${order-expiry.interval}", initialDelayString = "${order-expiry.interval}")
    public void closeExpiredOrders() {
        for (UUID orderId : paymentService.findExpiredOrderIds()) {
            try {
                transaction.executeWithoutResult(_ -> close(orderId));
            } catch (RuntimeException exception) {
                // The other orders must still be closed. This one is tried again in the next run.
                log.error("Could not close expired order {}", orderId, exception);
            }
        }
    }

    private void close(UUID orderId) {
        Long studentId = orderRepository
                .findStudentId(orderId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.ORDER_NOT_FOUND, orderId));
        // Same lock order as placing and completing an order.
        studentService
                .findEntityByIdForUpdate(studentId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.STUDENT_NOT_FOUND, studentId));
        if (!paymentService.findPaidOrderIdsForUpdate(List.of(orderId)).isEmpty()) {
            return;
        }
        Order order = orderRepository
                .findById(orderId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.ORDER_NOT_FOUND, orderId));
        if (order.getStatus() == EOrderStatus.PENDING) {
            order.setStatus(EOrderStatus.FAILURE);
            order.setReasonFailed(EXPIRED_REASON);
            order.setFailureCode(EFailureCode.EXPIRED);
        }
        // Also when an admin already changed the order by hand, otherwise every run would find it again.
        paymentService.cancelPendingPayments(List.of(orderId));
    }
}
