package com.backend.elearning.order.internal;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.backend.elearning.course.service.EnrollmentLookup;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.service.StudentService;
import com.backend.elearning.order.api.OrderCompletedEvent;
import com.backend.elearning.order.model.EOrderStatus;
import com.backend.elearning.order.model.Order;
import com.backend.elearning.payment.api.PaymentCompletedEvent;
import com.backend.elearning.payment.service.PaymentService;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class PaymentCompletedEventListenerTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private OrderDetailRepository orderDetailRepository;

    @Mock
    private StudentService studentService;

    @Mock
    private EnrollmentLookup enrollmentLookup;

    @Mock
    private PaymentService paymentService;

    @Mock
    private EarlierOrders earlierOrders;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private PaymentCompletedEventListener listener;

    @Test
    void readsTheOrderOnlyAfterLockingTheStudent() {
        Order completedOrder =
                Order.builder().id(1L).status(EOrderStatus.SUCCESS).build();
        when(orderRepository.findStudentId(1L)).thenReturn(Optional.of(7L));
        when(studentService.findEntityByIdForUpdate(7L)).thenReturn(Optional.of(new Student()));
        when(orderRepository.findById(1L)).thenReturn(Optional.of(completedOrder));

        listener.on(new PaymentCompletedEvent(1L, 200L));

        InOrder steps = inOrder(studentService, orderRepository);
        steps.verify(studentService).findEntityByIdForUpdate(7L);
        steps.verify(orderRepository).findById(1L);
        verify(paymentService, never()).recordRefund(any(), anyLong());
        verify(eventPublisher).publishEvent(new OrderCompletedEvent(1L, 7L, List.of()));
    }
}
