package com.backend.elearning.order.internal;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.service.CoursePromotions;
import com.backend.elearning.course.service.CourseService;
import com.backend.elearning.course.service.EnrollmentLookup;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.service.StudentService;
import com.backend.elearning.order.model.Cart;
import com.backend.elearning.order.model.Coupon;
import com.backend.elearning.order.model.Order;
import com.backend.elearning.order.model.OrderDetail;
import com.backend.elearning.order.model.OrderDetailPostDto;
import com.backend.elearning.order.model.OrderPostDto;
import com.backend.elearning.order.service.OrderService;
import com.backend.elearning.payment.service.PaymentService;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

@ExtendWith(MockitoExtension.class)
public class OrderServiceTest {

    private static final UUID ORDER_ID = UUID.randomUUID();

    @Mock
    private CoursePromotions coursePromotions;

    @Mock
    private StudentService studentService;

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private OrderDetailRepository orderDetailRepository;

    @Mock
    private CourseService courseService;

    @Mock
    private CartRepository cartRepository;

    @Mock
    private CouponUses couponUses;

    @Mock
    private PaymentService paymentService;

    @Mock
    private EnrollmentLookup enrollmentLookup;

    private OrderService orderService;

    @BeforeEach
    void setUp() {
        orderService = new OrderServiceImpl(
                orderRepository,
                orderDetailRepository,
                studentService,
                courseService,
                coursePromotions,
                cartRepository,
                couponUses,
                paymentService,
                enrollmentLookup,
                new EarlierOrders(paymentService),
                new OrderLock(orderRepository, studentService));
        Authentication authentication = mock(Authentication.class);
        when(authentication.getName()).thenReturn("student@example.com");
        SecurityContext securityContext = mock(SecurityContext.class);
        when(securityContext.getAuthentication()).thenReturn(authentication);
        SecurityContextHolder.setContext(securityContext);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testCreateOrder_WithCoupon() {
        // Given
        String couponCode = "DISCOUNT10";
        Coupon coupon = new Coupon();
        coupon.setId(1L);
        coupon.setDiscountPercent(10);
        OrderPostDto orderPostDto = new OrderPostDto(couponCode, List.of(new OrderDetailPostDto(1L)));

        Student student = new Student();
        student.setId(5L);
        student.setEmail("student@example.com");

        Order order = new Order();
        order.setId(ORDER_ID);
        OrderDetail orderDetail = new OrderDetail();
        orderDetail.setId(1L);

        when(couponUses.findUsableForUpdate(couponCode, 5L)).thenReturn(coupon);
        when(studentService.findEntityByEmailForUpdate("student@example.com")).thenReturn(Optional.of(student));
        when(orderRepository.saveAndFlush(Mockito.any(Order.class))).thenReturn(order);
        when(courseService.getCourseOnSale(anyLong())).thenReturn(paidCourse());
        when(cartRepository.findByUserEmailWithBuyLater("student@example.com")).thenReturn(new ArrayList<>());

        // When
        UUID orderId = orderService.createOrder(orderPostDto);

        // Then
        assertNotNull(orderId);
        verify(orderRepository, times(1)).saveAndFlush(any(Order.class));
        verify(orderDetailRepository, times(1)).saveAll(anyList());
        verify(paymentService).createPayment(ORDER_ID, "student@example.com", 180L);
    }

    @Test
    void testCreateOrder_WithoutCoupon() {
        // Given
        OrderPostDto orderPostDto = new OrderPostDto(null, List.of(new OrderDetailPostDto(1L)));

        Student student = new Student();
        student.setEmail("student@example.com");

        Order order = new Order();
        order.setId(ORDER_ID);

        when(studentService.findEntityByEmailForUpdate("student@example.com")).thenReturn(Optional.of(student));
        when(orderRepository.saveAndFlush(any(Order.class))).thenReturn(order);
        when(courseService.getCourseOnSale(anyLong())).thenReturn(paidCourse());
        when(cartRepository.findByUserEmailWithBuyLater("student@example.com")).thenReturn(new ArrayList<>());

        // When
        UUID orderId = orderService.createOrder(orderPostDto);

        // Then
        assertNotNull(orderId);
        verify(orderRepository, times(1)).saveAndFlush(any(Order.class));
        verify(orderDetailRepository, times(1)).saveAll(anyList());
        verify(paymentService).createPayment(ORDER_ID, "student@example.com", 200L);
    }

    @Test
    void testCreateOrder_WithInvalidStudent() {
        // Given
        OrderPostDto orderPostDto = new OrderPostDto(null, List.of(new OrderDetailPostDto(1L)));

        when(studentService.findEntityByEmailForUpdate("student@example.com")).thenReturn(Optional.empty());

        // When / Then
        assertThrows(RuntimeException.class, () -> orderService.createOrder(orderPostDto));
    }

    @Test
    void testCreateOrder_WithInvalidCourse() {
        // Given
        OrderPostDto orderPostDto = new OrderPostDto(null, List.of(new OrderDetailPostDto(1L)));

        Student student = new Student();
        student.setEmail("student@example.com");

        when(studentService.findEntityByEmailForUpdate("student@example.com")).thenReturn(Optional.of(student));
        when(courseService.getCourseOnSale(1L)).thenThrow(new ApplicationException(ErrorCode.COURSE_NOT_FOUND, 1L));

        // When / Then
        assertThrows(RuntimeException.class, () -> orderService.createOrder(orderPostDto));
    }

    @Test
    void testCreateOrder_WithCartClearance() {
        // Given
        OrderPostDto orderPostDto = new OrderPostDto(null, List.of(new OrderDetailPostDto(1L)));

        Student student = new Student();
        student.setEmail("student@example.com");

        Order order = new Order();
        order.setId(ORDER_ID);

        Cart cart = new Cart();
        when(studentService.findEntityByEmailForUpdate("student@example.com")).thenReturn(Optional.of(student));
        when(orderRepository.saveAndFlush(any(Order.class))).thenReturn(order);
        when(courseService.getCourseOnSale(anyLong())).thenReturn(paidCourse());
        when(cartRepository.findByUserEmailWithBuyLater("student@example.com")).thenReturn(List.of(cart));

        // When
        UUID orderId = orderService.createOrder(orderPostDto);

        // Then
        verify(cartRepository, times(1)).delete(cart);
    }

    private static Course paidCourse() {
        return Course.builder().id(1L).free(false).price(200L).build();
    }
}
