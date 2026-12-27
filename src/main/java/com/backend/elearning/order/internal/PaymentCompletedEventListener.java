package com.backend.elearning.order.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.util.VietnamClock;
import com.backend.elearning.course.service.EnrollmentLookup;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.service.StudentService;
import com.backend.elearning.order.api.OrderCompletedEvent;
import com.backend.elearning.order.model.EOrderStatus;
import com.backend.elearning.order.model.Order;
import com.backend.elearning.order.model.OrderDetail;
import com.backend.elearning.payment.api.PaymentCompletedEvent;
import com.backend.elearning.payment.service.PaymentService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PaymentCompletedEventListener {

    private final OrderRepository orderRepository;
    private final OrderDetailRepository orderDetailRepository;
    private final CartRepository cartRepository;
    private final StudentService studentService;
    private final EnrollmentLookup enrollmentLookup;
    private final PaymentService paymentService;
    private final EarlierOrders earlierOrders;
    private final EarningRecorder earningRecorder;
    private final VietnamClock clock;
    private final ApplicationEventPublisher eventPublisher;

    @ApplicationModuleListener
    public void on(PaymentCompletedEvent event) {
        Long studentId = orderRepository
                .findStudentId(event.orderId())
                .orElseThrow(() -> new ApplicationException(ErrorCode.ORDER_NOT_FOUND, event.orderId()));
        // Locked before the order is read, so two payments for the same course, or the same event delivered
        // twice at once, cannot both count as the first one.
        Student student = studentService
                .findEntityByIdForUpdate(studentId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.STUDENT_NOT_FOUND, studentId));
        Order order = orderRepository
                .findById(event.orderId())
                .orElseThrow(() -> new ApplicationException(ErrorCode.ORDER_NOT_FOUND, event.orderId()));
        List<OrderDetail> details = orderDetailRepository.findByOrderId(order.getId());

        // An event delivered again must not count the courses of this same order as owned.
        if (order.getStatus() != EOrderStatus.SUCCESS) {
            details = complete(order, details, student, event.amount());
        }
        eventPublisher.publishEvent(new OrderCompletedEvent(order.getId(), studentId, courseIds(details)));
    }

    /** Returns the details of the courses that the student did not own yet. */
    private List<OrderDetail> complete(Order order, List<OrderDetail> details, Student student, long amountPaid) {
        List<OrderDetail> otherDetails =
                orderDetailRepository.findByStudentIdAndCourseIds(student.getId(), courseIds(details)).stream()
                        .filter(detail -> !detail.getOrder().getId().equals(order.getId()))
                        .toList();
        List<OrderDetail> otherPaidDetails = earlierOrders.findPaid(otherDetails);

        Set<Long> ownedCourseIds = otherPaidDetails.stream()
                // A paid order that is not completed yet is handled after this one, and gets the refund.
                .filter(detail -> detail.getOrder().getStatus() == EOrderStatus.SUCCESS)
                .map(detail -> detail.getCourse().getId())
                .collect(Collectors.toSet());
        courseIds(details).stream()
                .filter(courseId -> enrollmentLookup.isEnrolled(student.getEmail(), courseId))
                .forEach(ownedCourseIds::add);

        // Set.add is false for an owned course, and for one listed twice in an old order.
        List<OrderDetail> newDetails = details.stream()
                .filter(detail -> ownedCourseIds.add(detail.getCourse().getId()))
                .toList();
        long refundAmount = amountPaid - shareOf(newDetails, details, amountPaid);
        if (refundAmount > 0) {
            paymentService.recordRefund(order.getId(), refundAmount);
        }

        details.stream().filter(detail -> !newDetails.contains(detail)).forEach(detail -> detail.setAlreadyOwned(true));

        // Read once, so the revenue and the earnings are in the same month.
        LocalDateTime completedAt = clock.now();
        order.setStatus(EOrderStatus.SUCCESS);
        order.setCompletedAt(completedAt);
        order.setReasonFailed(null);
        order.setFailureCode(null);
        earningRecorder.record(newDetails, completedAt);
        cartRepository.deleteCourses(student.getId(), courseIds(details));
        earlierOrders.cancelUnpaid(
                otherDetails.stream()
                        .filter(detail -> !otherPaidDetails.contains(detail))
                        .map(OrderDetail::getOrder)
                        .toList(),
                order.getId());
        return newDetails;
    }

    private static long shareOf(List<OrderDetail> part, List<OrderDetail> all, long amountPaid) {
        long total = totalPrice(all);
        return total == 0 ? amountPaid : amountPaid * totalPrice(part) / total;
    }

    private static long totalPrice(List<OrderDetail> details) {
        return details.stream().mapToLong(OrderDetail::getFinalPrice).sum();
    }

    private static List<Long> courseIds(List<OrderDetail> details) {
        return details.stream().map(detail -> detail.getCourse().getId()).toList();
    }
}
