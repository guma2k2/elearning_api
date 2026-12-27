package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.course.model.CourseStatus;
import com.backend.elearning.order.internal.OrderExpiry;
import com.backend.elearning.order.model.Cart;
import com.backend.elearning.order.model.ECartAvailability;
import com.backend.elearning.order.model.EOrderStatus;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

/** The cart keeps its courses until they are paid for. */
class CartTest extends PurchaseApiTest {

    private static final String CARTS = "/api/v1/carts";

    @Autowired
    private OrderExpiry orderExpiry;

    @RepeatedTest(3)
    void aCourseAddedTwiceAtOnceHasOneRow() throws Exception {
        List<String> errors = errorsWhenSentAtOnce(this::addToCart, this::addToCart, this::addToCart);

        assertThat(errors).containsOnlyNulls();
        assertThat(cart()).containsExactly(courseId);
        addToCart()
                .andExpect(jsonPath("$.data.id").value(rowOf(courseId).getId()))
                .andExpect(jsonPath("$.data.availability").value("AVAILABLE"));
    }

    @Test
    void onlyPaidCoursesLeaveTheCart() throws Exception {
        Long courseA = courseId;
        addToCart();
        Long courseB = newCourse(100_000L);
        addToCart();

        pay(placeOrder(null, courseA), "24");
        assertThat(cart()).containsExactlyInAnyOrder(courseA, courseB);

        placeOrder(null, courseA);
        setTime(NOW.plusMinutes(15));
        orderExpiry.closeExpiredOrders();
        assertThat(cart()).containsExactlyInAnyOrder(courseA, courseB);

        UUID cancelled = placeOrder(null, courseA);
        sendJson(
                put("/api/v1/admin/orders/{id}/status", cancelled),
                "{\"status\": \"FAILURE\", \"reason\": \"By phone\"}");
        assertThat(cart()).containsExactlyInAnyOrder(courseA, courseB);

        pay(placeOrder(null, courseA), PAID);
        assertThat(cart()).containsExactly(courseB);
    }

    @Test
    void aBuyLaterCourseLeavesTheCartToo() throws Exception {
        addToCart();
        mockMvc.perform(put(CARTS + "/{id}", rowOf(courseId).getId()).with(as(student, "STUDENT")));
        assertThat(rowOf(courseId).isBuyLater()).isTrue();

        pay(placeOrder(null, courseId), PAID);

        assertThat(cart()).isEmpty();
    }

    @Test
    void aCourseBoughtForNothingLeavesTheCart() throws Exception {
        addToCart();
        createCoupon(code, 100, null);

        UUID order = placeOrder(code, courseId);
        waitUntilEventsAreHandled();

        assertThat(order(order).getStatus()).isEqualTo(EOrderStatus.SUCCESS);
        assertThat(cart()).isEmpty();
    }

    @Test
    void theCartOfAnotherStudentDoesNotChange() throws Exception {
        addToCart();
        String buyer = student;
        Long course = courseId;
        createCourse();
        String other = otherStudent;
        mockMvc.perform(post(CARTS + "/add-to-cart/course/{id}", course).with(as(other, "STUDENT")));

        pay(placeOrderAs(buyer, null, course), PAID);

        assertThat(cart()).isEmpty();
        student = other;
        assertThat(cart()).containsExactly(course);
    }

    @Test
    void theCartTellsWhichCoursesCanBeBought() throws Exception {
        Long available = courseId;
        addToCart();
        Long owned = newCourse(100_000L);
        addToCart();
        enroll();
        Long ownedAndTakenDown = newCourse(100_000L);
        addToCart();
        enroll();
        updateCourse(course -> course.setStatus(CourseStatus.UNPUBLISHED));
        Long takenDown = newCourse(100_000L);
        addToCart();
        updateCourse(course -> course.setStatus(CourseStatus.UNPUBLISHED));

        assertAvailability(available, ECartAvailability.AVAILABLE);
        assertAvailability(owned, ECartAvailability.OWNED);
        assertAvailability(ownedAndTakenDown, ECartAvailability.OWNED);
        assertAvailability(takenDown, ECartAvailability.NOT_ON_SALE);
    }

    private ResultActions addToCart() throws Exception {
        return mockMvc.perform(
                post(CARTS + "/add-to-cart/course/{id}", courseId).with(as(student, "STUDENT")));
    }

    private void enroll() {
        transaction.executeWithoutResult(_ -> entityManager
                .createNativeQuery("insert into learning_course (student_id, course_id) values (:student, :course)")
                .setParameter("student", findStudent(student).getId())
                .setParameter("course", courseId)
                .executeUpdate());
    }

    private void assertAvailability(Long course, ECartAvailability expected) throws Exception {
        String response = body(mockMvc.perform(get(CARTS).with(as(student, "STUDENT"))));
        assertThat(JsonPath.<List<String>>read(response, "$.data[?(@.course.id == %d)].availability".formatted(course)))
                .containsExactly(expected.name());
    }

    private List<Long> cart() {
        return entityManager
                .createQuery("select c.course.id from Cart c where c.student.email = :email", Long.class)
                .setParameter("email", student)
                .getResultList();
    }

    private Cart rowOf(Long course) {
        return entityManager
                .createQuery(
                        "select c from Cart c where c.student.email = :email and c.course.id = :course", Cart.class)
                .setParameter("email", student)
                .setParameter("course", course)
                .getSingleResult();
    }
}
