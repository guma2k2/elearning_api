package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.User;
import com.backend.elearning.order.api.DailyRevenueDto;
import com.backend.elearning.order.internal.PurchaseEventRetry;
import com.backend.elearning.order.model.EFailureCode;
import com.backend.elearning.order.model.EOrderStatus;
import com.backend.elearning.order.service.OrderDetailService;
import com.backend.elearning.payment.api.PaymentReviewEvent;
import com.backend.elearning.payment.model.EPaymentStatus;
import com.backend.elearning.payment.model.EReviewReason;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Payments that VNPay reports as suspicious, and the admins who decide on them. */
class PaymentReviewTest extends PurchaseApiTest {

    private static final String CALLBACK = "/api/v1/payments/vn-pay-callback";
    private static final String REVIEWS = "/api/v1/admin/payments/reviews";
    private static final String REVIEW = "/api/v1/admin/payments/{id}/review";
    private static final String SUSPECTED = "07";
    private static final String CANCELLED = "24";
    private static final String ACCEPT = "ACCEPT";
    private static final String CLOSE = "CLOSE";

    @Autowired
    private OrderDetailService orderDetailService;

    @Autowired
    private PurchaseEventRetry purchaseEventRetry;

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    private Long adminId;
    private RequestPostProcessor admin;

    @BeforeEach
    void saveAdmin() {
        String email = "admin-" + code;
        User user = User.builder()
                .email(email)
                .firstName("Ad")
                .lastName("Min")
                .active(true)
                .role(ERole.ROLE_ADMIN)
                .build();
        transaction.executeWithoutResult(_ -> entityManager.persist(user));
        adminId = user.getId();
        admin = as(email, "ADMIN");
    }

    @AfterEach
    void cleanUp() {
        allowEverything();
        execute("delete from event_publication");
    }

    private void allowEverything() {
        execute("alter table payment drop constraint if exists blocked");
    }

    // --- Results from VNPay

    @Test
    void aServerFailureAsksVnPayToReportAgain() throws Exception {
        UUID order = placeOrder(null, courseId);
        // Fails only when the transaction is committed.
        execute("alter table payment add constraint blocked check (status <> 'COMPLETED') not valid");

        assertThat(notifyPayment(order, PAID)).isEqualTo("{\"RspCode\":\"99\",\"Message\":\"Unknown error\"}");
        assertThat(payment(order).getStatus()).isEqualTo(EPaymentStatus.PENDING);
        assertThat(payment(order).getResultAt()).isNull();

        allowEverything();
        assertThat(notifyPayment(order, PAID)).contains("\"00\"");
        waitUntilEventsAreHandled();
        assertThat(enrollments(student, courseId)).isEqualTo(1);
    }

    @ParameterizedTest
    @CsvSource({"07, 07, SUSPECTED_FRAUD", "07, 00, SUSPECTED_FRAUD", "00, 07, SUSPECTED_FRAUD", "00, 04, REVERSED"})
    void aSuspiciousPaymentWaitsForAnAdmin(String responseCode, String transactionStatus, EReviewReason reason)
            throws Exception {
        UUID order = placeOrder(null, courseId);
        long revenue = revenue();

        assertThat(body(mockMvc.perform(paymentResult(IPN, order, responseCode, transactionStatus))))
                .contains("\"00\"");
        waitUntilEventsAreHandled();

        assertUnderReview(order);
        assertThat(review(order))
                .containsEntry("order_id", order.toString())
                .containsEntry("student_email", student)
                .containsEntry("amount", 200_000)
                .containsEntry("reason", reason.name())
                .containsEntry("txn_ref", payment(order).getTxnRef())
                .containsEntry("bank_tran_no", BANK_TRAN_NO)
                .containsEntry("result_at", "2027-01-10T12:00:00Z");
        assertThat(revenue()).isEqualTo(revenue);
    }

    @Test
    void theStudentIsToldNotToPayAgain() throws Exception {
        UUID order = placeOrder(null, courseId);

        expectError(sendCallback(order, SUSPECTED), "400", ErrorCode.PAYMENT_UNDER_REVIEW);
        waitUntilEventsAreHandled();

        assertUnderReview(order);
    }

    @Test
    void aCancelledPaymentIsNotReviewed() throws Exception {
        UUID order = placeOrder(null, courseId);

        expectError(sendCallback(order, CANCELLED), "400", ErrorCode.PAYMENT_FAILED);
        waitUntilEventsAreHandled();

        assertThat(isListed(order)).isFalse();
        assertFailed(order, EFailureCode.PAYMENT_FAILED);
        assertThat(payment(order).getResultAt()).isEqualTo(utc(NOW));
    }

    @Test
    void aLaterSuccessEndsTheReview() throws Exception {
        UUID order = placeOrder(null, courseId);
        pay(order, SUSPECTED);

        pay(order, PAID);

        assertBought(order);
        assertThat(isListed(order)).isFalse();
        expectError(decide(order, CLOSE), "400", ErrorCode.PAYMENT_NOT_IN_REVIEW);
    }

    // --- Decisions

    @Test
    void acceptedPaymentGetsTheCourseAndCountsAsRevenue() throws Exception {
        UUID order = placeOrder(null, courseId);
        pay(order, SUSPECTED);
        long revenue = revenue();
        LocalDateTime decidedAt = NOW.plusDays(1);
        setTime(decidedAt);

        decide(order, ACCEPT).andExpect(jsonPath("$.status").value("204"));
        waitUntilEventsAreHandled();

        assertBought(order);
        assertThat(isListed(order)).isFalse();
        assertThat(payment(order).getPayDate()).isEqualTo(utc(decidedAt));
        assertThat(payment(order).getReviewedAt()).isEqualTo(utc(decidedAt));
        assertThat(payment(order).getReviewedBy()).isEqualTo(adminId);
        assertThat(payment(order).getRefundAmount()).isNull();
        assertThat(revenue()).isEqualTo(revenue + 200_000);
        expectError(decide(order, ACCEPT), "400", ErrorCode.PAYMENT_NOT_IN_REVIEW);
    }

    @Test
    void acceptedPaymentForAnOwnedCourseIsRefunded() throws Exception {
        UUID order = placeOrder(null, courseId);
        pay(order, SUSPECTED);
        pay(placeOrder(null, courseId), PAID);

        decide(order, ACCEPT);
        waitUntilEventsAreHandled();

        assertThat(payment(order).getRefundAmount()).isEqualTo(200_000L);
        assertThat(enrollments(student, courseId)).isEqualTo(1);
    }

    @Test
    void closedReviewIsFinalUnlessVnPayReportsASuccess() throws Exception {
        UUID order = placeOrder(null, courseId);
        pay(order, SUSPECTED);

        decide(order, CLOSE).andExpect(jsonPath("$.status").value("204"));
        waitUntilEventsAreHandled();
        assertFailed(order, EFailureCode.PAYMENT_FAILED);
        assertThat(payment(order).getReviewedBy()).isEqualTo(adminId);
        assertThat(payment(order).getPayDate()).isNull();

        pay(order, SUSPECTED);
        expectError(sendCallback(order, SUSPECTED), "400", ErrorCode.PAYMENT_FAILED);
        assertThat(isListed(order)).isFalse();
        assertFailed(order, EFailureCode.PAYMENT_FAILED);
        expectError(decide(order, CLOSE), "400", ErrorCode.PAYMENT_NOT_IN_REVIEW);

        pay(order, PAID);
        assertBought(order);
    }

    @Test
    void theOldestReviewComesFirst() throws Exception {
        UUID newer = placeOrder(null, courseId);
        UUID older = placeOrderAs(enrolledStudentOfAnotherCourse(), null, courseId);
        setTime(NOW.plusMinutes(1));
        pay(newer, SUSPECTED);
        setTime(NOW);
        pay(older, SUSPECTED);

        assertThat(reviews().stream().map(review -> review.get("order_id")))
                .containsSubsequence(older.toString(), newer.toString());
        mockMvc.perform(get(REVIEWS).param("pageSize", "1").with(admin))
                .andExpect(jsonPath("$.data.content.length()").value(1));
    }

    @Test
    void invalidDecisionsAreRefused() throws Exception {
        UUID order = placeOrder(null, courseId);

        expectError(decide(order, ACCEPT), "400", ErrorCode.PAYMENT_NOT_IN_REVIEW);
        pay(order, SUSPECTED);

        expectError(send(payment(order).getId(), "{}", admin), "400", ErrorCode.BAD_REQUEST);
        expectError(send(UUID.randomUUID(), decision(ACCEPT), admin), "400", ErrorCode.PAYMENT_NOT_FOUND);
        assertUnderReview(order);
    }

    @ParameterizedTest
    @ValueSource(strings = {"STUDENT", "INSTRUCTOR"})
    void onlyAdminsCanReview(String role) throws Exception {
        UUID order = placeOrder(null, courseId);
        pay(order, SUSPECTED);
        UUID payment = payment(order).getId();

        RequestPostProcessor caller = as(student, role);
        expectError(mockMvc.perform(get(REVIEWS).with(caller)), "403", ErrorCode.UNAUTHORIZED);
        expectError(send(payment, decision(ACCEPT), caller), "403", ErrorCode.UNAUTHORIZED);
        expectError(mockMvc.perform(get(REVIEWS).with(anonymous())), "401", ErrorCode.UNAUTHENTICATED);
        expectError(send(payment, decision(ACCEPT), anonymous()), "401", ErrorCode.UNAUTHENTICATED);
        assertUnderReview(order);
    }

    // --- Events

    @Test
    void aReplacedOrderIsReviewedToo() throws Exception {
        UUID old = placeOrder(null, courseId);
        placeOrder(null, courseId);
        assertFailed(old, EFailureCode.REPLACED);

        pay(old, SUSPECTED);
        assertUnderReview(old);
        assertThat(order(old).getReasonFailed()).startsWith("Replaced by order");

        decide(old, ACCEPT);
        waitUntilEventsAreHandled();
        assertBought(old);
    }

    @Test
    void aLateReviewEventDoesNotChangeAPaidOrder() throws Exception {
        UUID order = placeOrder(null, courseId);
        pay(order, PAID);

        transaction.executeWithoutResult(_ -> eventPublisher.publishEvent(new PaymentReviewEvent(order)));
        waitUntilEventsAreHandled();

        assertBought(order);
    }

    @Test
    void aFailedReviewEventIsRetried() throws Exception {
        UUID order = placeOrder(null, courseId);
        Long studentId = order(order).getStudent().getId();
        // Without a student, the listener fails.
        setStudent(order, null);
        notifyPayment(order, SUSPECTED);
        await().until(() -> failedReviewEvents() == 1);
        assertThat(order(order).getStatus()).isEqualTo(EOrderStatus.PENDING);

        setStudent(order, studentId);
        purchaseEventRetry.retryFailedEvents();
        waitUntilEventsAreHandled();

        assertUnderReview(order);
    }

    // --- Requests at once

    @RepeatedTest(3)
    void onlyOneOfTwoAdminsDecides() throws Exception {
        UUID order = placeOrder(null, courseId);
        pay(order, SUSPECTED);

        List<String> errors = errorsWhenSentAtOnce(() -> decide(order, ACCEPT), () -> decide(order, CLOSE));
        waitUntilEventsAreHandled();

        assertThat(errors).containsExactlyInAnyOrder(null, ErrorCode.PAYMENT_NOT_IN_REVIEW.getCode());
        if (errors.getFirst() == null) {
            assertBought(order);
        } else {
            assertFailed(order, EFailureCode.PAYMENT_FAILED);
        }
    }

    @RepeatedTest(3)
    void aSuccessDuringTheDecisionCountsOnce() throws Exception {
        UUID order = placeOrder(null, courseId);
        pay(order, SUSPECTED);

        List<String> errors = errorsWhenSentAtOnce(
                () -> decide(order, CLOSE), () -> sendCallback(order, PAID), () -> sendCallback(order, PAID));
        waitUntilEventsAreHandled();

        assertThat(errors.getFirst()).isIn(null, ErrorCode.PAYMENT_NOT_IN_REVIEW.getCode());
        assertThat(errors.subList(1, 3)).containsOnlyNulls();
        assertBought(order);
        assertThat(payment(order).getRefundAmount()).isNull();
    }

    // --- Helpers

    private void assertUnderReview(UUID order) throws Exception {
        assertFailed(order, EFailureCode.UNDER_REVIEW);
        assertThat(isListed(order)).isTrue();
        assertThat(payment(order).getPayDate()).isNull();
    }

    private void assertFailed(UUID order, EFailureCode failureCode) {
        assertThat(order(order).getStatus()).isEqualTo(EOrderStatus.FAILURE);
        assertThat(order(order).getFailureCode()).isEqualTo(failureCode);
        assertThat(payment(order).getStatus()).isEqualTo(EPaymentStatus.FAILED);
        assertThat(enrollments(student, courseId)).isZero();
    }

    private void assertBought(UUID order) {
        assertThat(order(order).getStatus()).isEqualTo(EOrderStatus.SUCCESS);
        assertThat(order(order).getFailureCode()).isNull();
        assertThat(order(order).getReasonFailed()).isNull();
        assertThat(payment(order).getStatus()).isEqualTo(EPaymentStatus.COMPLETED);
        assertThat(enrollments(student, courseId)).isEqualTo(1);
    }

    private ResultActions sendCallback(UUID order, String resultCode) throws Exception {
        return mockMvc.perform(
                paymentResult(CALLBACK, order, resultCode, resultCode).with(as(student, "STUDENT")));
    }

    private ResultActions decide(UUID order, String decision) throws Exception {
        return send(payment(order).getId(), decision(decision), admin);
    }

    private ResultActions send(UUID payment, String json, RequestPostProcessor caller) throws Exception {
        return mockMvc.perform(put(REVIEW, payment)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .with(caller));
    }

    private static String decision(String decision) {
        return "{\"decision\": \"%s\"}".formatted(decision);
    }

    private List<Map<String, Object>> reviews() throws Exception {
        return JsonPath.read(
                body(mockMvc.perform(get(REVIEWS).param("pageSize", "1000").with(admin))), "$.data.content");
    }

    private Map<String, Object> review(UUID order) throws Exception {
        return reviews().stream()
                .filter(review -> order.toString().equals(review.get("order_id")))
                .findFirst()
                .orElseThrow();
    }

    private boolean isListed(UUID order) throws Exception {
        return reviews().stream().anyMatch(review -> order.toString().equals(review.get("order_id")));
    }

    private long revenue() {
        LocalDate start = NOW.toLocalDate().withDayOfYear(1);
        return orderDetailService.findDailyRevenue(start, start.plusYears(1), ZoneOffset.UTC, null).stream()
                .mapToLong(DailyRevenueDto::total)
                .sum();
    }

    private String enrolledStudentOfAnotherCourse() {
        String buyer = enrolledStudent;
        createCourse();
        return buyer;
    }

    private void setStudent(UUID order, Long studentId) {
        execute("update orders set student_id = %d where id = '%s'".formatted(studentId, order));
    }

    private long failedReviewEvents() {
        return ((Number) entityManager
                        .createNativeQuery("select count(*) from event_publication"
                                + " where event_type like '%.PaymentReviewEvent' and status = 'FAILED'")
                        .getSingleResult())
                .longValue();
    }

    private void execute(String sql) {
        transaction.executeWithoutResult(
                _ -> entityManager.createNativeQuery(sql).executeUpdate());
    }
}
