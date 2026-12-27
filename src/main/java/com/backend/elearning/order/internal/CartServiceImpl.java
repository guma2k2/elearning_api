package com.backend.elearning.order.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.CourseListGetVM;
import com.backend.elearning.course.service.CourseService;
import com.backend.elearning.course.service.EnrollmentLookup;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.service.StudentService;
import com.backend.elearning.order.model.Cart;
import com.backend.elearning.order.model.CartListGetVM;
import com.backend.elearning.order.model.ECartAvailability;
import com.backend.elearning.order.service.CartService;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
public class CartServiceImpl implements CartService {
    private final CartRepository cartRepository;
    private final StudentService studentService;
    private final CourseService courseService;
    private final EnrollmentLookup enrollmentLookup;

    public CartServiceImpl(
            CartRepository cartRepository,
            StudentService studentService,
            CourseService courseService,
            EnrollmentLookup enrollmentLookup) {
        this.cartRepository = cartRepository;
        this.studentService = studentService;
        this.courseService = courseService;
        this.enrollmentLookup = enrollmentLookup;
    }

    @Override
    @Transactional
    public CartListGetVM addCourseToCart(Long courseId) {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        log.info("received email from token: {}", email);
        // Locked, so two requests at once cannot both add the course.
        Student student = studentService
                .findEntityByEmailForUpdate(email)
                .orElseThrow(() -> new ApplicationException(ErrorCode.STUDENT_NOT_FOUND));
        enrollmentLookup.requireNotEnrolled(courseId);
        Course course = courseService.getCourseOnSale(courseId);
        Optional<Cart> cartOptional = cartRepository.findByEmailAndCourseId(courseId, email);
        if (cartOptional.isEmpty()) {
            Cart cart = Cart.builder()
                    .course(course)
                    .student(student)
                    .buyLater(false)
                    .build();

            cartRepository.saveAndFlush(cart);
            CourseListGetVM courseListGetVM = courseService.getCourseListGetVMById(courseId);
            return new CartListGetVM(cart.getId(), courseListGetVM, cart.isBuyLater(), ECartAvailability.AVAILABLE);
        }
        Cart existedCart = cartOptional.get();
        CourseListGetVM courseListGetVM = courseService.getCourseListGetVMById(courseId);
        return new CartListGetVM(
                existedCart.getId(), courseListGetVM, existedCart.isBuyLater(), ECartAvailability.AVAILABLE);
    }

    @Override
    @Transactional
    public void deleteCourseInCart(Long cartId) {
        Cart cart = cartRepository
                .findById(cartId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.CART_NOT_FOUND, cartId));
        SecurityUtils.requireCurrentUser(cart.getStudent().getEmail());
        cartRepository.delete(cart);
    }

    @Override
    @Transactional
    public void updateCartBuyLater(Long cartId) {
        Cart cart = cartRepository
                .findById(cartId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.CART_NOT_FOUND, cartId));
        SecurityUtils.requireCurrentUser(cart.getStudent().getEmail());
        boolean newStatus = !cart.isBuyLater();
        cartRepository.updateCartBuyLater(newStatus, cartId);
    }

    @Override
    public List<CartListGetVM> listCartForUser() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        List<Cart> carts = cartRepository.findByUserEmail(email);
        List<Long> courseIds =
                carts.stream().map(cart -> cart.getCourse().getId()).toList();
        Map<Long, CourseListGetVM> courses = courseService.getCourseListGetVMsByIds(courseIds);
        Set<Long> ownedCourseIds = enrollmentLookup.findEnrolledCourseIds(email, courseIds);
        Set<Long> courseIdsOnSale = courseService.findCourseIdsOnSale(courseIds);
        return carts.stream()
                .map(cart -> {
                    Long courseId = cart.getCourse().getId();
                    return new CartListGetVM(
                            cart.getId(),
                            courses.get(courseId),
                            cart.isBuyLater(),
                            availabilityOf(courseId, ownedCourseIds, courseIdsOnSale));
                })
                .toList();
    }

    private static ECartAvailability availabilityOf(
            Long courseId, Set<Long> ownedCourseIds, Set<Long> courseIdsOnSale) {
        if (ownedCourseIds.contains(courseId)) {
            return ECartAvailability.OWNED;
        }
        return courseIdsOnSale.contains(courseId) ? ECartAvailability.AVAILABLE : ECartAvailability.NOT_ON_SALE;
    }
}
