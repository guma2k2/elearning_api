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
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class PaymentCompletedEventListenerTest {

    private static final UUID ORDER_ID = UUID.randomUUID();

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
                Order.builder().id(ORDER_ID).status(EOrderStatus.SUCCESS).build();
        when(orderRepository.findStudentId(ORDER_ID)).thenReturn(Optional.of(7L));
        when(studentService.findEntityByIdForUpdate(7L)).thenReturn(Optional.of(new Student()));
        when(orderRepository.findById(ORDER_ID)).thenReturn(Optional.of(completedOrder));

        listener.on(new PaymentCompletedEvent(ORDER_ID, 200L));

        InOrder steps = inOrder(studentService, orderRepository);
        steps.verify(studentService).findEntityByIdForUpdate(7L);
        steps.verify(orderRepository).findById(ORDER_ID);
        verify(paymentService, never()).recordRefund(any(), anyLong());
        verify(eventPublisher).publishEvent(new OrderCompletedEvent(ORDER_ID, 7L, List.of()));
    }
}
