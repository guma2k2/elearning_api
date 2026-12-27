package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.order.model.EOrderStatus;
import com.backend.elearning.order.model.Order;
import com.backend.elearning.payment.model.EPaymentStatus;
import com.backend.elearning.payment.model.Payment;
import com.jayway.jsonpath.JsonPath;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** Checks that a student keeps at most one unpaid order for a course. */
class RepeatedOrderTest extends CourseApiTest {

    private static final String ORDERS = "/api/v1/orders";
    private static final String VN_PAY = "/api/v1/payments/vn-pay";
    private static final int PARALLEL_ORDERS = 5;

    @Test
    void newOrderReplacesTheUnpaidOneForTheSameCourse() throws Exception {
        UUID oldOrder = placeOrder(otherStudent, courseId);
        UUID newOrder = placeOrder(otherStudent, courseId);

        assertThat(order(oldOrder).getStatus()).isEqualTo(EOrderStatus.FAILURE);
        assertThat(order(oldOrder).getReasonFailed()).contains(newOrder.toString());
        assertThat(payment(oldOrder).getStatus()).isEqualTo(EPaymentStatus.FAILED);
        assertUnpaid(newOrder);
        expectError(startPayment(otherStudent, oldOrder), "400", ErrorCode.PAYMENT_ALREADY_PROCESSED);
        startPayment(otherStudent, newOrder).andExpect(jsonPath("$.status").value("200"));
    }

    @Test
    void onlyTheStudentsOwnOrdersWithASharedCourseAreReplaced() throws Exception {
        String student = otherStudent;
        Long courseA = courseId;
        createCourse();
        Long courseB = courseId;
        createCourse();
        Long courseC = courseId;
        UUID sharedOrder = placeOrder(student, courseA, courseB);
        UUID unrelatedOrder = placeOrder(student, courseC);
        UUID anotherStudentsOrder = placeOrder(otherStudent, courseA);

        placeOrder(student, courseA);

        assertThat(order(sharedOrder).getStatus()).isEqualTo(EOrderStatus.FAILURE);
        assertUnpaid(unrelatedOrder);
        assertUnpaid(anotherStudentsOrder);
    }

    @Test
    void repeatedCourseInOneOrderIsRefused() throws Exception {
        expectError(sendOrder(otherStudent, null, courseId, courseId), "400", ErrorCode.BAD_REQUEST);

        assertThat(orders(otherStudent)).isEmpty();
    }

    @Test
    void refusedOrderCancelsNothing() throws Exception {
        String student = enrolledStudent;
        Long ownedCourse = courseId;
        createCourse();
        UUID unpaidOrder = placeOrder(student, courseId);

        expectError(sendOrder(student, null, courseId, ownedCourse), "400", ErrorCode.COURSE_ALREADY_ENROLLED);
        expectError(sendOrder(student, "\"missing\"", courseId), "400", ErrorCode.COUPON_NOT_FOUND);
        expectError(sendOrder(student, null, courseId, UNKNOWN_ID), "400", ErrorCode.COURSE_NOT_FOUND);

        assertUnpaid(unpaidOrder);
        assertThat(orders(student)).hasSize(1);
    }

    @Test
    void paidCourseIsRefusedBeforeTheEnrollmentIsSaved() throws Exception {
        UUID paidOrder = placeOrder(otherStudent, courseId);
        transaction.executeWithoutResult(_ -> completePayment(paidOrder));

        expectError(sendOrder(otherStudent, null, courseId), "400", ErrorCode.COURSE_ALREADY_ENROLLED);

        assertThat(payment(paidOrder).getStatus()).isEqualTo(EPaymentStatus.COMPLETED);
        assertThat(orders(otherStudent)).hasSize(1);
    }

    @Test
    void orderSentWhileThePaymentIsSavedWaitsAndIsRefused() throws Exception {
        UUID paidOrder = placeOrder(otherStudent, courseId);

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<ResultActions> response = transaction.execute(_ -> {
                completePayment(paidOrder);
                entityManager.flush();
                Future<ResultActions> sent = executor.submit(() -> sendOrder(otherStudent, null, courseId));
                assertThatThrownBy(() -> sent.get(1, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);
                return sent;
            });

            expectError(response.get(), "400", ErrorCode.COURSE_ALREADY_ENROLLED);
        }
    }

    @Test
    void onlyOneOfSeveralOrdersSentAtOnceStaysUnpaid() throws Exception {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<UUID>> sent = new ArrayList<>();
            for (int i = 0; i < PARALLEL_ORDERS; i++) {
                sent.add(executor.submit(() -> placeOrder(otherStudent, courseId)));
            }
            for (Future<UUID> orderId : sent) {
                orderId.get();
            }
        }

        List<Order> orders = orders(otherStudent);
        assertThat(orders).hasSize(PARALLEL_ORDERS);
        assertThat(orders)
                .filteredOn(order -> order.getStatus() == EOrderStatus.PENDING)
                .singleElement()
                .satisfies(order -> assertUnpaid(order.getId()));
        assertThat(orders)
                .filteredOn(order -> payment(order.getId()).getStatus() == EPaymentStatus.PENDING)
                .hasSize(1);
    }

    private UUID placeOrder(String student, Long... courseIds) throws Exception {
        String response = sendOrder(student, null, courseIds)
                .andExpect(jsonPath("$.status").value("200"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return UUID.fromString(JsonPath.read(response, "$.data"));
    }

    private ResultActions sendOrder(String student, String couponJson, Long... courseIds) throws Exception {
        String details =
                Arrays.stream(courseIds).map("{\"course_id\": %d}"::formatted).collect(Collectors.joining(", "));
        return mockMvc.perform(post(ORDERS)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"coupon_code\": %s, \"order_details\": [%s]}".formatted(couponJson, details))
                .with(as(student, "STUDENT")));
    }

    private ResultActions startPayment(String student, UUID orderId) throws Exception {
        return mockMvc.perform(post(VN_PAY)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"order_id\": \"%s\"}".formatted(orderId))
                .with(as(student, "STUDENT")));
    }

    private void completePayment(UUID orderId) {
        payment(orderId).setStatus(EPaymentStatus.COMPLETED);
    }

    private void assertUnpaid(UUID orderId) {
        assertThat(order(orderId).getStatus()).isEqualTo(EOrderStatus.PENDING);
        assertThat(payment(orderId).getStatus()).isEqualTo(EPaymentStatus.PENDING);
    }

    private Order order(UUID orderId) {
        return entityManager.find(Order.class, orderId);
    }

    private Payment payment(UUID orderId) {
        return entityManager
                .createQuery("select p from Payment p where p.orderId = :orderId", Payment.class)
                .setParameter("orderId", orderId)
                .getSingleResult();
    }

    private List<Order> orders(String student) {
        return entityManager
                .createQuery("select o from Order o where o.student.email = :email", Order.class)
                .setParameter("email", student)
                .getResultList();
    }
}
