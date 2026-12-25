package com.backend.elearning.order.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyBoolean;
import static org.mockito.Mockito.anyLong;
import static org.mockito.Mockito.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.CourseListGetVM;
import com.backend.elearning.course.service.CourseService;
import com.backend.elearning.course.service.EnrollmentLookup;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.service.StudentService;
import com.backend.elearning.order.model.Cart;
import com.backend.elearning.order.model.CartListGetVM;
import com.backend.elearning.order.service.CartService;
import java.util.List;
import java.util.Optional;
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
public class CartServiceTest {
    @Mock
    private CartRepository cartRepository;

    @Mock
    private StudentService studentService;

    @Mock
    private CourseService courseService;

    @Mock
    private EnrollmentLookup enrollmentLookup;

    @Mock
    private SecurityContext securityContext;

    @Mock
    private Authentication authentication;

    private CartService cartService;

    @BeforeEach
    public void beforeEach() {
        cartService = new CartServiceImpl(cartRepository, studentService, courseService, enrollmentLookup);
        SecurityContextHolder.setContext(securityContext);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void addCourseToCart_shouldAddCourseToCart_whenCourseIsNotInCart() {
        // Given
        String email = "student@example.com";
        Long courseId = 1L;
        Student student = new Student();
        Course course = new Course();
        Cart cart =
                Cart.builder().course(course).student(student).buyLater(false).build();
        CourseListGetVM courseListGetVM = new CourseListGetVM(
                1L, // id
                "Introduction to Java", // title
                "Learn the basics of Java programming", // headline
                "Beginner", // level
                "introduction-to-java", // slug
                "10h 30m", // totalDurationCourse
                25, // totalLectures
                4.7, // averageRating
                1500, // ratingCount
                "https://example.com/images/java.png", // image
                4999L,
                1999L,
                false, // price
                "John Doe" // createdBy
                );

        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.getName()).thenReturn(email);
        when(studentService.findEntityByEmail(email)).thenReturn(Optional.of(student));
        when(courseService.findEntityById(courseId)).thenReturn(Optional.of(course));
        when(cartRepository.findByEmailAndCourseId(courseId, email)).thenReturn(Optional.empty());
        when(cartRepository.saveAndFlush(Mockito.any(Cart.class))).thenReturn(cart);
        when(courseService.getCourseListGetVMById(courseId)).thenReturn(courseListGetVM);

        // When
        CartListGetVM result = cartService.addCourseToCart(courseId);

        // Then
        assertNotNull(result);
        assertEquals(courseListGetVM, result.course());
        assertFalse(result.buyLater());

        verify(cartRepository, times(1)).saveAndFlush(any(Cart.class));
    }

    @Test
    void addCourseToCart_shouldReturnExistedCart_whenCourseIsAlreadyInCart() {
        // Given
        String email = "student@example.com";
        Long courseId = 1L;
        Student student = new Student();
        Course course = new Course();
        Cart existingCart =
                Cart.builder().course(course).student(student).buyLater(false).build();
        CourseListGetVM courseListGetVM = new CourseListGetVM(
                1L, // id
                "Introduction to Java", // title
                "Learn the basics of Java programming", // headline
                "Beginner", // level
                "introduction-to-java", // slug
                "10h 30m", // totalDurationCourse
                25, // totalLectures
                4.7, // averageRating
                1500, // ratingCount
                "https://example.com/images/java.png", // image
                4999L,
                1999L,
                false, // price
                "John Doe" // createdBy
                );

        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.getName()).thenReturn(email);
        when(studentService.findEntityByEmail(email)).thenReturn(Optional.of(student));
        when(courseService.findEntityById(courseId)).thenReturn(Optional.of(course));
        when(cartRepository.findByEmailAndCourseId(courseId, email)).thenReturn(Optional.of(existingCart));
        when(courseService.getCourseListGetVMById(courseId)).thenReturn(courseListGetVM);

        // When
        CartListGetVM result = cartService.addCourseToCart(courseId);

        // Then
        assertNotNull(result);
        assertEquals(existingCart.getId(), result.id());
        assertEquals(courseListGetVM, result.course());
        assertFalse(result.buyLater());

        verify(cartRepository, never()).saveAndFlush(any(Cart.class));
    }

    @Test
    void addCourseToCart_shouldThrowNotFoundException_whenStudentNotFound() {
        // Given
        String email = "student@example.com";
        Long courseId = 1L;

        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.getName()).thenReturn(email);
        when(studentService.findEntityByEmail(email)).thenReturn(Optional.empty());

        // When and then
        assertThrows(ApplicationException.class, () -> cartService.addCourseToCart(courseId));

        verify(cartRepository, never()).findByEmailAndCourseId(anyLong(), anyString());
        verify(cartRepository, never()).saveAndFlush(any(Cart.class));
    }

    @Test
    void deleteCourseInCart_shouldDeleteCart_whenCartExists() {
        // Given
        Long cartId = 1L;
        Cart cart = cartOf("student@example.com");
        authenticateAs("student@example.com");

        when(cartRepository.findById(cartId)).thenReturn(Optional.of(cart));

        // When
        cartService.deleteCourseInCart(cartId);

        // Then
        verify(cartRepository, times(1)).delete(cart);
    }

    @Test
    void deleteCourseInCart_shouldThrowException_whenCartDoesNotExist() {
        // Given
        Long cartId = 1L;

        when(cartRepository.findById(cartId)).thenReturn(Optional.empty());

        // When and then
        assertThrows(ApplicationException.class, () -> cartService.deleteCourseInCart(cartId));

        verify(cartRepository, never()).delete(any(Cart.class));
    }

    @Test
    void updateCartBuyLater_shouldUpdateBuyLaterStatus_whenCartExists() {
        // Given
        Long cartId = 1L;
        Cart cart = cartOf("student@example.com");
        cart.setBuyLater(false);
        authenticateAs("student@example.com");

        when(cartRepository.findById(cartId)).thenReturn(Optional.of(cart));

        // When
        cartService.updateCartBuyLater(cartId);

        // Then
        verify(cartRepository, times(1)).updateCartBuyLater(true, cartId);
    }

    @Test
    void updateCartBuyLater_shouldThrowException_whenCartDoesNotExist() {
        // Given
        Long cartId = 1L;

        when(cartRepository.findById(cartId)).thenReturn(Optional.empty());

        // When and then
        assertThrows(ApplicationException.class, () -> cartService.updateCartBuyLater(cartId));

        verify(cartRepository, never()).updateCartBuyLater(anyBoolean(), anyLong());
    }

    @Test
    void shouldRejectChange_whenCartBelongsToAnotherStudent() {
        when(cartRepository.findById(1L)).thenReturn(Optional.of(cartOf("victim@example.com")));
        authenticateAs("other@example.com");

        ApplicationException onDelete =
                assertThrows(ApplicationException.class, () -> cartService.deleteCourseInCart(1L));
        ApplicationException onUpdate =
                assertThrows(ApplicationException.class, () -> cartService.updateCartBuyLater(1L));

        assertEquals(ErrorCode.UNAUTHORIZED, onDelete.getErrorCode());
        assertEquals(ErrorCode.UNAUTHORIZED, onUpdate.getErrorCode());
        verify(cartRepository, never()).delete(any(Cart.class));
        verify(cartRepository, never()).updateCartBuyLater(anyBoolean(), anyLong());
    }

    private static Cart cartOf(String email) {
        return Cart.builder().student(Student.builder().email(email).build()).build();
    }

    private void authenticateAs(String email) {
        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.getName()).thenReturn(email);
    }

    @Test
    void listCartForUser_shouldReturnCartListForUser() {
        // Given
        String email = "student@example.com";
        Cart cart1 = new Cart();
        cart1.setId(1L);
        cart1.setBuyLater(false);
        Cart cart2 = new Cart();
        cart2.setId(2L);
        cart2.setBuyLater(true);

        Course course1 = new Course();
        course1.setId(1L);
        cart1.setCourse(course1);

        Course course2 = new Course();
        course2.setId(2L);
        cart2.setCourse(course2);

        CourseListGetVM courseListGetVM1 = new CourseListGetVM(
                1L, // id
                "Introduction to Java", // title
                "Learn the basics of Java programming", // headline
                "Beginner", // level
                "introduction-to-java", // slug
                "10h 30m", // totalDurationCourse
                25, // totalLectures
                4.7, // averageRating
                1500, // ratingCount
                "https://example.com/images/java.png", // image
                4999L,
                1999L,
                false, // price
                "John Doe" // createdBy
                );
        CourseListGetVM courseListGetVM2 = new CourseListGetVM(
                2L,
                "Advanced Java",
                "Deep dive into Java",
                "Advanced",
                "advanced-java",
                "15h 45m",
                35,
                4.9,
                3000,
                "https://example.com/images/java_advanced.png",
                7999L,
                1999L,
                false,
                "Jane Smith");

        List<Cart> carts = List.of(cart1, cart2);
        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.getName()).thenReturn(email);
        when(cartRepository.findByUserEmail(email)).thenReturn(carts);
        when(courseService.getCourseListGetVMById(1L)).thenReturn(courseListGetVM1);
        when(courseService.getCourseListGetVMById(2L)).thenReturn(courseListGetVM2);

        // When
        List<CartListGetVM> result = cartService.listCartForUser();

        // Then
        assertEquals(2, result.size());
        assertEquals(courseListGetVM1, result.get(0).course());
        assertEquals(courseListGetVM2, result.get(1).course());
        assertEquals(cart1.isBuyLater(), result.get(0).buyLater());
        assertEquals(cart2.isBuyLater(), result.get(1).buyLater());

        verify(cartRepository, times(1)).findByUserEmail(email);
        verify(courseService, times(1)).getCourseListGetVMById(1L);
        verify(courseService, times(1)).getCourseListGetVMById(2L);
    }
}
