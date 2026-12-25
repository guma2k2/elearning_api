package com.backend.elearning.order.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.CourseGetVM;
import com.backend.elearning.course.service.CourseService;
import com.backend.elearning.course.service.EnrollmentLookup;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.service.StudentService;
import com.backend.elearning.order.model.Cart;
import com.backend.elearning.order.model.Coupon;
import com.backend.elearning.order.model.EOrderStatus;
import com.backend.elearning.order.model.Order;
import com.backend.elearning.order.model.OrderDetail;
import com.backend.elearning.order.model.OrderDetailPostDto;
import com.backend.elearning.order.model.OrderDetailVM;
import com.backend.elearning.order.model.OrderPostDto;
import com.backend.elearning.order.model.OrderStatusPostVM;
import com.backend.elearning.order.model.OrderVM;
import com.backend.elearning.order.service.CouponService;
import com.backend.elearning.order.service.OrderService;
import com.backend.elearning.payment.service.PaymentService;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
public class OrderServiceImpl implements OrderService {

    private final OrderRepository orderRepository;
    private final OrderDetailRepository orderDetailRepository;
    private final StudentService studentService;
    private final CourseService courseService;
    private final CouponRepository couponRepository;
    private final CartRepository cartRepository;
    private final CouponService couponService;
    private final PaymentService paymentService;
    private final EnrollmentLookup enrollmentLookup;
    private final EarlierOrders earlierOrders;

    public OrderServiceImpl(
            OrderRepository orderRepository,
            OrderDetailRepository orderDetailRepository,
            StudentService studentService,
            CourseService courseService,
            CouponRepository couponRepository,
            CartRepository cartRepository,
            CouponService couponService,
            PaymentService paymentService,
            EnrollmentLookup enrollmentLookup,
            EarlierOrders earlierOrders) {
        this.orderRepository = orderRepository;
        this.orderDetailRepository = orderDetailRepository;
        this.studentService = studentService;
        this.courseService = courseService;
        this.couponRepository = couponRepository;
        this.cartRepository = cartRepository;
        this.couponService = couponService;
        this.paymentService = paymentService;
        this.enrollmentLookup = enrollmentLookup;
        this.earlierOrders = earlierOrders;
    }

    @Override
    @Transactional
    public Long createOrder(OrderPostDto orderPostDto) {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        log.info("received orderPostDto: {}", orderPostDto);
        log.info("received email from token: {}", email);
        List<Long> courseIds = orderPostDto.orderDetails().stream()
                .map(OrderDetailPostDto::courseId)
                .toList();
        if (new HashSet<>(courseIds).size() < courseIds.size()) {
            throw new ApplicationException(ErrorCode.BAD_REQUEST);
        }
        // Locked before the checks, so orders that a student sends at once cannot all pass them.
        Student student = studentService
                .findEntityByEmailForUpdate(email)
                .orElseThrow(() -> new ApplicationException(ErrorCode.STUDENT_NOT_FOUND, email));
        courseIds.forEach(enrollmentLookup::requireNotEnrolled);
        List<OrderDetail> earlierDetails =
                orderDetailRepository.findByStudentIdAndCourseIds(student.getId(), courseIds);
        // The enrollment is saved shortly after the payment, so a paid course may not be enrolled yet.
        earlierOrders.findPaid(earlierDetails).stream().findFirst().ifPresent(detail -> {
            throw new ApplicationException(
                    ErrorCode.COURSE_ALREADY_ENROLLED, detail.getCourse().getId());
        });
        if (orderPostDto.couponCode() != null) {
            couponService.getByCode(orderPostDto.couponCode());
        }
        Coupon coupon = orderPostDto.couponCode() != null
                ? couponRepository.findByCode(orderPostDto.couponCode()).orElseThrow()
                : null;
        Order order =
                Order.builder().status(EOrderStatus.PENDING).student(student).build();
        if (coupon != null) {
            order.setCoupon(coupon);
        }
        Order savedOrder = orderRepository.saveAndFlush(order);
        List<OrderDetail> orderDetails = new ArrayList<>();
        for (OrderDetailPostDto orderPostDetail : orderPostDto.orderDetails()) {
            Long courseId = orderPostDetail.courseId();
            Course course = courseService
                    .findEntityById(courseId)
                    .orElseThrow(() -> new ApplicationException(ErrorCode.COURSE_NOT_FOUND, courseId));
            OrderDetail orderDetail = OrderDetail.builder()
                    .order(savedOrder)
                    .course(course)
                    .price(course.isFree() ? 0L : course.getPrice())
                    .build();
            orderDetails.add(orderDetail);
            List<Cart> carts = cartRepository.findByUserEmailWithBuyLater(email);
            if (carts.size() > 0) {
                for (Cart cart : carts) {
                    cartRepository.delete(cart);
                }
            }
        }
        orderDetailRepository.saveAll(orderDetails);

        long total = orderDetails.stream().mapToLong(OrderDetail::getPrice).sum();
        if (coupon != null) {
            total -= coupon.getDiscountPercent() * total / 100;
        }
        paymentService.createPendingPayment(savedOrder.getId(), email, total);
        earlierOrders.cancelUnpaid(earlierDetails, savedOrder.getId());
        return savedOrder.getId();
    }

    @Override
    public List<OrderVM> findAllByUserId() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        List<Order> orders = orderRepository.findAllByStudent(email);
        List<OrderVM> orderVMS = orders.stream()
                .map(order -> {
                    Long orderId = order.getId();
                    Coupon coupon = order.getCoupon();
                    AtomicReference<Long> totalPrice = new AtomicReference<>(0L);
                    List<OrderDetail> orderDetails = orderDetailRepository.findByOrderId(orderId);
                    List<OrderDetailVM> orderDetailVMS = orderDetails.stream()
                            .map(orderDetail -> {
                                Long courseId = orderDetail.getCourse().getId();
                                Course course =
                                        courseService.findEntityById(courseId).orElseThrow();
                                CourseGetVM courseVM = CourseGetVM.fromModel(course);
                                totalPrice.updateAndGet(v -> v + orderDetail.getPrice());
                                return OrderDetailVM.fromModel(orderDetail, courseVM);
                            })
                            .toList();
                    Long total = totalPrice.get();
                    if (coupon != null) {
                        total = total - coupon.getDiscountPercent() * total / 100;
                    }
                    return OrderVM.fromModel(order, orderDetailVMS, total);
                })
                .toList();
        return orderVMS;
    }

    @Override
    public List<OrderVM> findAllByUserIdAndStatus(EOrderStatus status) {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        List<Order> orders = orderRepository.findAllByStudentAndStatus(email, status);
        List<OrderVM> orderVMS = orders.stream()
                .map(order -> {
                    Long orderId = order.getId();
                    Coupon coupon = order.getCoupon();
                    AtomicReference<Long> totalPrice = new AtomicReference<>(0L);
                    List<OrderDetail> orderDetails = orderDetailRepository.findByOrderId(orderId);
                    List<OrderDetailVM> orderDetailVMS = orderDetails.stream()
                            .map(orderDetail -> {
                                Long courseId = orderDetail.getCourse().getId();
                                Course course =
                                        courseService.findEntityById(courseId).orElseThrow();
                                CourseGetVM courseVM = CourseGetVM.fromModel(course);
                                totalPrice.updateAndGet(v -> v + orderDetail.getPrice());
                                return OrderDetailVM.fromModel(orderDetail, courseVM);
                            })
                            .toList();
                    Long total = totalPrice.get();
                    if (coupon != null) {
                        total = total - coupon.getDiscountPercent() * total / 100;
                    }
                    return OrderVM.fromModel(order, orderDetailVMS, total);
                })
                .toList();
        return orderVMS;
    }

    @Override
    public void updateOrderStatus(Long orderId, OrderStatusPostVM orderStatusPostVM) {
        log.info("received orderStatusPostVM: {}", orderStatusPostVM);
        Order order = orderRepository.findById(orderId).orElseThrow();
        if (orderStatusPostVM.status().equals(EOrderStatus.FAILURE) && orderStatusPostVM.reason() != null) {
            order.setReasonFailed(orderStatusPostVM.reason());
        }
        order.setStatus(orderStatusPostVM.status());
        orderRepository.saveAndFlush(order);
    }

    @Override
    public PageResponse<OrderVM> getPageableOrders(
            int pageNum, int pageSize, Long keyword, EOrderStatus status, String date) {

        Pageable pageable = PageRequest.of(pageNum, pageSize);
        Page<Order> orderPage = null;
        if (keyword != null && status != null) {
            orderPage = orderRepository.findAllCustomWithStatusAndId(pageable, status, keyword, date);
        } else {
            if (keyword != null) {
                orderPage = orderRepository.findAllCustomWithId(pageable, keyword, date);
            } else if (status != null) {
                orderPage = orderRepository.findAllCustomWithStatus(pageable, status, date);
            } else {
                if (date != null) {
                    orderPage = orderRepository.findAllCustomAndDate(pageable, date);
                } else {
                    orderPage = orderRepository.findAllCustom(pageable);
                }
            }
        }
        List<Order> orders = orderPage.getContent();
        List<OrderVM> orderVMS = orders.stream()
                .map(order -> {
                    Long orderId = order.getId();
                    Coupon coupon = order.getCoupon();
                    AtomicReference<Long> totalPrice = new AtomicReference<>(0L);
                    List<OrderDetail> orderDetails = orderDetailRepository.findByOrderId(orderId);
                    List<OrderDetailVM> orderDetailVMS = orderDetails.stream()
                            .map(orderDetail -> {
                                Long courseId = orderDetail.getCourse().getId();
                                Course course = courseService
                                        .findEntityById(courseId)
                                        .orElseThrow(
                                                () -> new ApplicationException(ErrorCode.COURSE_NOT_FOUND, courseId));
                                CourseGetVM courseVM = CourseGetVM.fromModel(course);
                                totalPrice.updateAndGet(v -> v + orderDetail.getPrice());
                                return OrderDetailVM.fromModel(orderDetail, courseVM);
                            })
                            .toList();
                    Long total = totalPrice.get();
                    if (coupon != null) {
                        total = total - coupon.getDiscountPercent() * total / 100;
                    }
                    return OrderVM.fromModel(order, orderDetailVMS, total);
                })
                .toList();
        return new PageResponse<>(pageNum, pageSize, orderPage.getTotalPages(), orderPage.getTotalElements(), orderVMS);
    }

    @Override
    public long findTotalOrders() {
        return orderRepository.findTotalOrders();
    }
}
