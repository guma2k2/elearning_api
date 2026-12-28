package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.backend.elearning.order.model.Coupon;
import com.backend.elearning.order.model.EOrderStatus;
import com.backend.elearning.order.model.Order;
import com.backend.elearning.payment.api.PaymentCompletedEvent;
import com.backend.elearning.payment.internal.VNPayUtils;
import com.backend.elearning.payment.model.EPaymentStatus;
import com.backend.elearning.payment.model.Payment;
import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.modulith.events.core.EventPublicationRegistry;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Pays through VNPay's notification, and checks who is enrolled and what has to be refunded. */
class ExtraPaymentTest extends CourseApiTest {

    private static final String IPN = "/api/v1/payments/vn-pay-ipn";
    private static final String CALLBACK = "/api/v1/payments/vn-pay-callback";
    private static final String PAID = "00";
    private static final String CANCELLED = "24";
    private static final long PRICE_A = 200_000L;
    private static final long PRICE_B = 300_000L;

    @Autowired
    private EventPublicationRegistry eventPublications;

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    private String student;
    private Long courseA;
    private Long courseB;

    @BeforeEach
    void createSecondCourse() {
        student = otherStudent;
        courseA = courseId;
        createCourse();
        courseB = courseId;
        updateCourse(course -> course.setPrice(PRICE_B));
    }

    @Test
    void normalPurchaseHasNothingToRefund() throws Exception {
        UUID order = placeOrder(null, courseA, courseB);

        pay(order, PAID);

        assertThat(order(order).getStatus()).isEqualTo(EOrderStatus.SUCCESS);
        assertThat(enrollments(courseA)).isEqualTo(1);
        assertThat(enrollments(courseB)).isEqualTo(1);
        assertThat(payment(order).getRefundAmount()).isNull();
    }

    @Test
    void latePaymentOfACancelledOrderGetsTheCourse() throws Exception {
        UUID oldOrder = placeOrder(null, courseA);
        UUID newOrder = placeOrder(null, courseA);

        pay(oldOrder, PAID);

        assertThat(order(oldOrder).getStatus()).isEqualTo(EOrderStatus.SUCCESS);
        assertThat(order(oldOrder).getReasonFailed()).isNull();
        assertThat(enrollments(courseA)).isEqualTo(1);
        assertThat(payment(oldOrder).getRefundAmount()).isNull();
        assertThat(order(newOrder).getStatus()).isEqualTo(EOrderStatus.FAILURE);
        assertThat(payment(newOrder).getStatus()).isEqualTo(EPaymentStatus.FAILED);
    }

    @Test
    void secondPaymentForTheSameCourseIsRefundedCompletely() throws Exception {
        UUID oldOrder = placeOrder(null, courseA);
        UUID newOrder = placeOrder(null, courseA);
        pay(newOrder, PAID);

        pay(oldOrder, PAID);
        assertThat(pay(oldOrder, PAID)).isEqualTo("02");

        assertThat(enrollments(courseA)).isEqualTo(1);
        assertThat(payment(newOrder).getRefundAmount()).isNull();
        assertThat(payment(oldOrder).getStatus()).isEqualTo(EPaymentStatus.COMPLETED);
        assertThat(payment(oldOrder).getRefundAmount()).isEqualTo(PRICE_A);
    }

    @Test
    void onlyTheOwnedCourseOfAMixedOrderIsRefunded() throws Exception {
        UUID mixedOrder = placeOrder(null, courseA, courseB);
        pay(placeOrder(null, courseA), PAID);

        pay(mixedOrder, PAID);

        assertThat(enrollments(courseA)).isEqualTo(1);
        assertThat(enrollments(courseB)).isEqualTo(1);
        assertThat(payment(mixedOrder).getRefundAmount()).isEqualTo(PRICE_A);
    }

    @Test
    void refundOfAMixedOrderIncludesTheCoupon_evenIfItChangesLater() throws Exception {
        String code = "TEN-" + courseA;
        saveCoupon(code, 10);
        UUID mixedOrder = placeOrder(code, courseA, courseB);
        pay(placeOrder(null, courseA), PAID);
        transaction.executeWithoutResult(_ -> entityManager
                .createQuery("update Coupon c set c.discountPercent = 50 where c.code = :code")
                .setParameter("code", code)
                .executeUpdate());

        pay(mixedOrder, PAID);

        assertThat(payment(mixedOrder).getAmount()).isEqualTo(450_000L);
        assertThat(payment(mixedOrder).getRefundAmount()).isEqualTo(180_000L);
    }

    @Test
    void failedPaymentHasNothingToRefund() throws Exception {
        UUID oldOrder = placeOrder(null, courseA);
        pay(placeOrder(null, courseA), PAID);

        pay(oldOrder, CANCELLED);

        assertThat(payment(oldOrder).getStatus()).isEqualTo(EPaymentStatus.FAILED);
        assertThat(payment(oldOrder).getRefundAmount()).isNull();
    }

    @Test
    void paymentEventDeliveredAgainRefundsNothing() throws Exception {
        UUID order = placeOrder(null, courseA);
        pay(order, PAID);

        transaction.executeWithoutResult(_ -> eventPublisher.publishEvent(new PaymentCompletedEvent(order, PRICE_A)));
        waitUntilEventsAreHandled();

        assertThat(payment(order).getRefundAmount()).isNull();
        assertThat(enrollments(courseA)).isEqualTo(1);
    }

    @RepeatedTest(3)
    void onlyOneOfTwoPaymentsAtOnceIsRefunded() throws Exception {
        UUID oldOrder = placeOrder(null, courseA);
        UUID newOrder = placeOrder(null, courseA);

        atOnce(() -> notifyPayment(oldOrder, PAID), () -> notifyPayment(newOrder, PAID));
        waitUntilEventsAreHandled();

        assertThat(enrollments(courseA)).isEqualTo(1);
        assertThat(List.of(payment(oldOrder), payment(newOrder)))
                .extracting(Payment::getRefundAmount)
                .filteredOn(Objects::nonNull)
                .containsExactly(PRICE_A);
    }

    @RepeatedTest(3)
    void orderSentWhileAPaymentArrivesNeverStaysPayable() throws Exception {
        UUID oldOrder = placeOrder(null, courseA);

        List<String> responses = atOnce(() -> notifyPayment(oldOrder, PAID), () -> sendOrder(null, courseA));
        waitUntilEventsAreHandled();

        assertThat(responses.getLast()).doesNotContain("internal_error");
        assertThat(order(oldOrder).getStatus()).isEqualTo(EOrderStatus.SUCCESS);
        assertThat(payment(oldOrder).getRefundAmount()).isNull();
        assertThat(entityManager
                        .createQuery(
                                "select p from Payment p join Student s on s.id = p.studentId where s.email = :email",
                                Payment.class)
                        .setParameter("email", student)
                        .getResultList())
                .noneMatch(payment -> payment.getStatus() == EPaymentStatus.PENDING);
    }

    @RepeatedTest(3)
    void joiningAFreeCourseWhileAPaymentArrivesEnrollsOnce() throws Exception {
        UUID order = placeOrder(null, courseB);
        updateCourse(course -> course.setFree(true));

        List<String> responses = atOnce(() -> notifyPayment(order, PAID), this::joinFreeCourse);
        waitUntilEventsAreHandled();

        assertThat(responses.getLast()).doesNotContain("internal_error");
        assertThat(enrollments(courseB)).isEqualTo(1);
    }

    @Test
    void notificationAndReturnToTheWebsiteAtOnceCountAsOnePayment() throws Exception {
        UUID order = placeOrder(null, courseA);

        List<String> responses =
                atOnce(() -> notifyPayment(order, PAID), () -> send(paymentResult(CALLBACK, order, PAID)));
        waitUntilEventsAreHandled();

        assertThat(responses).noneMatch(response -> response.contains("internal_error"));
        assertThat(enrollments(courseA)).isEqualTo(1);
        assertThat(payment(order).getRefundAmount()).isNull();
    }

    private UUID placeOrder(String coupon, Long... courseIds) throws Exception {
        return UUID.fromString(JsonPath.read(sendOrder(coupon, courseIds), "$.data"));
    }

    private String sendOrder(String coupon, Long... courseIds) throws Exception {
        String details =
                Arrays.stream(courseIds).map("{\"course_id\": %d}"::formatted).collect(Collectors.joining(", "));
        String couponJson = coupon == null ? "null" : "\"" + coupon + "\"";
        return send(post("/api/v1/orders")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"coupon_code\": %s, \"order_details\": [%s]}".formatted(couponJson, details)));
    }

    private String joinFreeCourse() throws Exception {
        return send(post("/api/v1/learning-course").param("courseId", courseB.toString()));
    }

    private String send(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.with(as(student, "STUDENT")))
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    private String pay(UUID orderId, String resultCode) throws Exception {
        String response = notifyPayment(orderId, resultCode);
        waitUntilEventsAreHandled();
        return JsonPath.read(response, "$.RspCode");
    }

    private String notifyPayment(UUID orderId, String resultCode) throws Exception {
        return mockMvc.perform(paymentResult(IPN, orderId, resultCode))
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    private MockHttpServletRequestBuilder paymentResult(String url, UUID orderId, String resultCode) {
        Payment payment = payment(orderId);
        Map<String, String> params = new HashMap<>(Map.of(
                "vnp_TmnCode",
                "TESTTMN",
                "vnp_TxnRef",
                payment.getTxnRef(),
                "vnp_Amount",
                String.valueOf(payment.getAmount() * 100),
                "vnp_PayDate",
                "20261225101500",
                "vnp_ResponseCode",
                resultCode,
                "vnp_TransactionStatus",
                resultCode));
        params.put("vnp_SecureHash", VNPayUtils.hmacSHA512("test-secret", VNPayUtils.getPaymentURL(params, false)));
        MockHttpServletRequestBuilder request = get(url);
        params.forEach(request::param);
        return request;
    }

    private List<String> atOnce(Callable<String> first, Callable<String> second) throws Exception {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<String>> responses = executor.invokeAll(List.of(first, second));
            return List.of(responses.getFirst().get(), responses.getLast().get());
        }
    }

    /** Events are stored in the same transaction as the change, so none can be missed here. */
    private void waitUntilEventsAreHandled() {
        await().until(() -> eventPublications.findIncompletePublications().isEmpty());
    }

    private void saveCoupon(String code, int percent) {
        transaction.executeWithoutResult(_ -> entityManager.persist(Coupon.builder()
                .code(code)
                .discountPercent(percent)
                .startTime(Instant.now().minus(1, ChronoUnit.DAYS))
                .endTime(Instant.now().plus(1, ChronoUnit.DAYS))
                .build()));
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

    private long enrollments(Long course) {
        return entityManager
                .createQuery(
                        "select count(lc) from LearningCourse lc where lc.student.email = :email and lc.course.id = :course",
                        Long.class)
                .setParameter("email", student)
                .setParameter("course", course)
                .getSingleResult();
    }
}
