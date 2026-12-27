package com.backend.elearning.order.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.service.StudentService;
import com.backend.elearning.order.model.Order;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Component;

/** Lets only one transaction at a time change the orders of a student. */
@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class OrderLock {

    OrderRepository orderRepository;
    StudentService studentService;

    /** Locks the student before the order is read, like placing, completing and expiring an order. */
    public Order findForUpdate(UUID orderId) {
        Long studentId = orderRepository
                .findStudentId(orderId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.ORDER_NOT_FOUND, orderId));
        studentService
                .findEntityByIdForUpdate(studentId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.STUDENT_NOT_FOUND, studentId));
        return orderRepository
                .findById(orderId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.ORDER_NOT_FOUND, orderId));
    }
}
