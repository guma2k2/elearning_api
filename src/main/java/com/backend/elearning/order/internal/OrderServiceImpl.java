package com.backend.elearning.order.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.common.util.Discounts;
import com.backend.elearning.common.util.LocalTimes;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.CourseGetVM;
import com.backend.elearning.course.service.CoursePromotions;
import com.backend.elearning.course.service.CourseService;
import com.backend.elearning.course.service.EnrollmentLookup;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.service.StaffTimeZones;
import com.backend.elearning.identity.service.StudentService;
import com.backend.elearning.order.model.AdminOrderVM;
import com.backend.elearning.order.model.Coupon;
import com.backend.elearning.order.model.EFailureCode;
import com.backend.elearning.order.model.EOrderStatus;
import com.backend.elearning.order.model.Order;
import com.backend.elearning.order.model.OrderDetail;
import com.backend.elearning.order.model.OrderDetailPostDto;
import com.backend.elearning.order.model.OrderDetailVM;
import com.backend.elearning.order.model.OrderPostDto;
import com.backend.elearning.order.model.OrderStatusPostVM;
import com.backend.elearning.order.model.OrderStatusVM;
import com.backend.elearning.order.model.OrderVM;
import com.backend.elearning.order.service.OrderService;
import com.backend.elearning.payment.service.PaymentService;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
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
    private final CoursePromotions coursePromotions;
    private final CouponUses couponUses;
    private final PaymentService paymentService;
    private final EnrollmentLookup enrollmentLookup;
    private final EarlierOrders earlierOrders;
    private final OrderLock orderLock;
    private final StaffTimeZones staffTimeZones;

    public OrderServiceImpl(
            OrderRepository orderRepository,
            OrderDetailRepository orderDetailRepository,
            StudentService studentService,
            CourseService courseService,
            CoursePromotions coursePromotions,
            CouponUses couponUses,
            PaymentService paymentService,
            EnrollmentLookup enrollmentLookup,
            EarlierOrders earlierOrders,
            OrderLock orderLock,
            StaffTimeZones staffTimeZones) {
        this.orderRepository = orderRepository;
        this.orderDetailRepository = orderDetailRepository;
        this.studentService = studentService;
        this.courseService = courseService;
        this.coursePromotions = coursePromotions;
        this.couponUses = couponUses;
        this.paymentService = paymentService;
        this.enrollmentLookup = enrollmentLookup;
        this.earlierOrders = earlierOrders;
        this.orderLock = orderLock;
        this.staffTimeZones = staffTimeZones;
    }

    @Override
    @Transactional
    public UUID createOrder(OrderPostDto orderPostDto) {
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
        List<Course> courses =
                courseIds.stream().map(courseService::getCourseOnSale).toList();
        Map<Long, Integer> promotions = coursePromotions.findRunningDiscounts(courseIds);
        Coupon coupon = orderPostDto.couponCode() != null
                ? couponUses.findUsableForUpdate(orderPostDto.couponCode(), student.getId())
                : null;
        boolean alreadyFree = courses.stream().allMatch(course -> promotionPrice(course, promotions) == 0);
        // A coupon that saves nothing stays available for another order.
        Coupon usedCoupon = alreadyFree ? null : coupon;

        Order savedOrder = orderRepository.saveAndFlush(Order.builder()
                .status(EOrderStatus.PENDING)
                .student(student)
                .coupon(usedCoupon)
                .build());
        int couponPercent = usedCoupon != null ? usedCoupon.getDiscountPercent() : 0;
        List<OrderDetail> orderDetails = courses.stream()
                .map(course -> OrderDetail.builder()
                        .order(savedOrder)
                        .course(course)
                        .price(originalPrice(course))
                        .finalPrice(Discounts.apply(promotionPrice(course, promotions), couponPercent))
                        .build())
                .toList();
        orderDetailRepository.saveAll(orderDetails);

        paymentService.createPayment(savedOrder.getId(), student.getId(), totalOf(orderDetails));
        List<Order> replacedOrders = new ArrayList<>(
                earlierDetails.stream().map(OrderDetail::getOrder).toList());
        if (usedCoupon != null) {
            orderRepository.findByStudentIdAndCouponId(student.getId(), usedCoupon.getId()).stream()
                    .filter(order -> !order.getId().equals(savedOrder.getId()))
                    .forEach(replacedOrders::add);
        }
        earlierOrders.cancelUnpaid(replacedOrders, savedOrder.getId());
        return savedOrder.getId();
    }

    @Override
    public List<OrderVM> findAllByUserId() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        List<Order> orders = orderRepository.findAllByStudent(email);
        List<OrderVM> orderVMS = orders.stream().map(this::toVM).toList();
        return orderVMS;
    }

    @Override
    @Transactional(readOnly = true)
    public OrderStatusVM getOrderStatus(UUID orderId) {
        return orderRepository
                .findStatus(orderId, SecurityUtils.currentUserEmail())
                .orElseThrow(() -> new ApplicationException(ErrorCode.ORDER_NOT_FOUND, orderId));
    }

    @Override
    public List<OrderVM> findAllByUserIdAndStatus(EOrderStatus status) {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        List<Order> orders = orderRepository.findAllByStudentAndStatus(email, status);
        List<OrderVM> orderVMS = orders.stream().map(this::toVM).toList();
        return orderVMS;
    }

    @Override
    @Transactional
    public void updateOrderStatus(UUID orderId, OrderStatusPostVM orderStatusPostVM) {
        log.info("received orderStatusPostVM: {}", orderStatusPostVM);
        Order order = orderLock.findForUpdate(orderId);
        boolean canBeCancelled = order.getStatus() == EOrderStatus.PENDING
                && orderStatusPostVM.status() == EOrderStatus.FAILURE
                // The order becomes successful shortly after its payment.
                && paymentService.findPaidOrderIdsForUpdate(List.of(orderId)).isEmpty();
        if (!canBeCancelled) {
            throw new ApplicationException(
                    ErrorCode.INVALID_ORDER_STATUS, orderId, order.getStatus(), orderStatusPostVM.status());
        }
        order.setStatus(EOrderStatus.FAILURE);
        order.setReasonFailed(orderStatusPostVM.reason());
        order.setFailureCode(EFailureCode.CANCELLED_BY_ADMIN);
        paymentService.cancelPendingPayments(List.of(orderId));
    }

    @Override
    public PageResponse<AdminOrderVM> getPageableOrders(
            int pageNum,
            int pageSize,
            @Nullable UUID keyword,
            @Nullable EOrderStatus status,
            @Nullable LocalDateTime from,
            @Nullable LocalDateTime to,
            @Nullable String timezone) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new ApplicationException(ErrorCode.BAD_REQUEST);
        }
        ZoneId zone = staffTimeZones.ofRequest(timezone);
        Instant start = from == null ? null : LocalTimes.toInstant(from, zone);
        // The whole last second counts, because the time of an order has microseconds.
        Instant end = to == null ? null : LocalTimes.toInstant(to, zone).plusSeconds(1);

        Pageable pageable = PageRequest.of(pageNum, pageSize);
        Page<Order> orderPage;
        if (keyword != null && status != null) {
            orderPage = orderRepository.findAllCustomWithStatusAndId(pageable, status, keyword, start, end);
        } else if (keyword != null) {
            orderPage = orderRepository.findAllCustomWithId(pageable, keyword, start, end);
        } else if (status != null) {
            orderPage = orderRepository.findAllCustomWithStatus(pageable, status, start, end);
        } else {
            orderPage = orderRepository.findAllCustom(pageable, start, end);
        }
        List<Order> orders = orderPage.getContent();
        List<AdminOrderVM> orderVMS = orders.stream()
                .map(order -> AdminOrderVM.from(toVM(order), order.getReasonFailed()))
                .toList();
        return new PageResponse<>(pageNum, pageSize, orderPage.getTotalPages(), orderPage.getTotalElements(), orderVMS);
    }

    private OrderVM toVM(Order order) {
        List<OrderDetail> orderDetails = orderDetailRepository.findByOrderId(order.getId());
        List<OrderDetailVM> orderDetailVMS = orderDetails.stream()
                .map(orderDetail -> {
                    Long courseId = orderDetail.getCourse().getId();
                    Course course = courseService
                            .findEntityById(courseId)
                            .orElseThrow(() -> new ApplicationException(ErrorCode.COURSE_NOT_FOUND, courseId));
                    return OrderDetailVM.fromModel(orderDetail, CourseGetVM.fromModel(course));
                })
                .toList();
        return OrderVM.fromModel(order, orderDetailVMS, totalOf(orderDetails));
    }

    private static long originalPrice(Course course) {
        return course.isFree() ? 0 : course.getPrice();
    }

    private static long promotionPrice(Course course, Map<Long, Integer> promotions) {
        return Discounts.apply(originalPrice(course), promotions.getOrDefault(course.getId(), 0));
    }

    private static long totalOf(List<OrderDetail> orderDetails) {
        return orderDetails.stream().mapToLong(OrderDetail::getFinalPrice).sum();
    }
}
