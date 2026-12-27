package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.order.model.Cart;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Checks that a student cannot buy a course they are already enrolled in. */
class OwnedCoursePurchaseTest extends CourseApiTest {

    private static final String ADD_TO_CART = "/api/v1/carts/add-to-cart/course/{id}";
    private static final String CARTS = "/api/v1/carts";
    private static final String CART = "/api/v1/carts/{id}";
    private static final String ORDERS = "/api/v1/orders";

    @Test
    void newCourseCanBeAddedChangedDeletedAndOrdered() throws Exception {
        RequestPostProcessor student = as(otherStudent, "STUDENT");

        addToCart(student).andExpect(jsonPath("$.status").value("200"));
        Long cartId = onlyCart(otherStudent).getId();
        mockMvc.perform(put(CART, cartId).with(student))
                .andExpect(jsonPath("$.status").value("204"));
        assertThat(onlyCart(otherStudent).isBuyLater()).isTrue();
        mockMvc.perform(delete(CART, cartId).with(student))
                .andExpect(jsonPath("$.status").value("204"));
        assertThat(carts(otherStudent)).isEmpty();

        order(student, courseId).andExpect(jsonPath("$.status").value("200"));
        assertThat(orders(otherStudent)).isEqualTo(1);
        assertThat(payments(otherStudent)).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void ownedCourseCannotBeAddedOrOrdered(boolean free) throws Exception {
        updateCourse(course -> course.setFree(free));
        transaction.executeWithoutResult(_ -> enroll(enrolledStudent));
        RequestPostProcessor student = as(enrolledStudent, "STUDENT");

        expectError(addToCart(student), "400", ErrorCode.COURSE_ALREADY_ENROLLED);
        expectError(order(student, courseId), "400", ErrorCode.COURSE_ALREADY_ENROLLED);

        assertNothingBought(enrolledStudent);
        assertThat(carts(enrolledStudent)).isEmpty();
    }

    @Test
    void orderWithAnOwnedAndANewCourseIsRefusedCompletely() throws Exception {
        String email = enrolledStudent;
        Long ownedCourse = courseId;
        createCourse();
        saveCart(email, courseId);
        RequestPostProcessor student = as(email, "STUDENT");

        expectError(order(student, courseId, ownedCourse), "400", ErrorCode.COURSE_ALREADY_ENROLLED);
        assertNothingBought(email);
        assertThat(carts(email)).hasSize(1);

        order(student, courseId).andExpect(jsonPath("$.status").value("200"));
        assertThat(carts(email)).hasSize(1);
    }

    @Test
    void cartItemOfAnOwnedCourseCanStillBeListedChangedAndDeleted() throws Exception {
        Long cartId = saveCart(enrolledStudent, courseId);
        RequestPostProcessor student = as(enrolledStudent, "STUDENT");

        mockMvc.perform(get(CARTS).with(student))
                .andExpect(jsonPath("$.data.length()").value(1));
        mockMvc.perform(put(CART, cartId).with(student))
                .andExpect(jsonPath("$.status").value("204"));
        mockMvc.perform(delete(CART, cartId).with(student))
                .andExpect(jsonPath("$.status").value("204"));

        assertThat(carts(enrolledStudent)).isEmpty();
    }

    @Test
    void anotherStudentsCartItemCannotBeChanged() throws Exception {
        Long cartId = saveCart(otherStudent, courseId);
        RequestPostProcessor other = as(enrolledStudent, "STUDENT");

        expectError(mockMvc.perform(put(CART, cartId).with(other)), "403", ErrorCode.UNAUTHORIZED);
        expectError(mockMvc.perform(delete(CART, cartId).with(other)), "403", ErrorCode.UNAUTHORIZED);

        assertThat(onlyCart(otherStudent).isBuyLater()).isFalse();
    }

    @Test
    void orderDuringTheEnrollmentIsCompleteAndTheNextOneIsRefused() throws Exception {
        RequestPostProcessor student = as(otherStudent, "STUDENT");

        sendDuringEnrollment(otherStudent, () -> order(student, courseId))
                .andExpect(jsonPath("$.status").value("200"));
        assertThat(orders(otherStudent)).isEqualTo(1);
        assertThat(payments(otherStudent)).isEqualTo(1);

        expectError(order(student, courseId), "400", ErrorCode.COURSE_ALREADY_ENROLLED);
        assertThat(orders(otherStudent)).isEqualTo(1);
    }

    @Test
    void unknownCoursesAndAnonymousCallersAreRefused() throws Exception {
        RequestPostProcessor student = as(otherStudent, "STUDENT");
        Long knownCourse = courseId;

        expectError(order(student, knownCourse, UNKNOWN_ID), "400", ErrorCode.COURSE_NOT_FOUND);
        assertNothingBought(otherStudent);
        expectError(order(anonymous(), knownCourse), "401", ErrorCode.UNAUTHENTICATED);
        expectError(addToCart(anonymous()), "401", ErrorCode.UNAUTHENTICATED);
        for (var request : List.of(get(CARTS), put(CART, UNKNOWN_ID), delete(CART, UNKNOWN_ID))) {
            expectError(mockMvc.perform(request.with(anonymous())), "401", ErrorCode.UNAUTHENTICATED);
        }

        courseId = UNKNOWN_ID;
        expectError(addToCart(student), "400", ErrorCode.COURSE_NOT_FOUND);
    }

    private ResultActions addToCart(RequestPostProcessor caller) throws Exception {
        return mockMvc.perform(post(ADD_TO_CART, courseId).with(caller));
    }

    private ResultActions order(RequestPostProcessor caller, Long... courseIds) throws Exception {
        String details =
                Arrays.stream(courseIds).map("{\"course_id\": %d}"::formatted).collect(Collectors.joining(", "));
        return mockMvc.perform(post(ORDERS)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"order_details\": [%s]}".formatted(details))
                .with(caller));
    }

    private void assertNothingBought(String student) {
        assertThat(orders(student)).isZero();
        assertThat(payments(student)).isZero();
    }

    private Long saveCart(String student, Long course) {
        return transaction.execute(_ -> {
            Cart cart = Cart.builder()
                    .student(findStudent(student))
                    .course(entityManager.getReference(Course.class, course))
                    .build();
            entityManager.persist(cart);
            return cart.getId();
        });
    }

    private Cart onlyCart(String student) {
        List<Cart> carts = carts(student);
        assertThat(carts).hasSize(1);
        return carts.getFirst();
    }

    private List<Cart> carts(String student) {
        return entityManager
                .createQuery("select c from Cart c where c.student.email = :email", Cart.class)
                .setParameter("email", student)
                .getResultList();
    }

    private long orders(String student) {
        return count("select count(o) from Order o where o.student.email = :email", student);
    }

    private long payments(String student) {
        return count(
                "select count(p) from Payment p join Student s on s.id = p.studentId where s.email = :email", student);
    }

    private long count(String query, String student) {
        return entityManager
                .createQuery(query, Long.class)
                .setParameter("email", student)
                .getSingleResult();
    }
}
