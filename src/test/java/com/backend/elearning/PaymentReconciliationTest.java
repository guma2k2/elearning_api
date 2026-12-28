package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.order.internal.OrderExpiry;
import com.backend.elearning.order.model.EFailureCode;
import com.backend.elearning.order.model.EOrderStatus;
import com.backend.elearning.payment.internal.PaymentReconciliation;
import com.backend.elearning.payment.internal.VNPayUtils;
import com.backend.elearning.payment.model.EPaymentStatus;
import com.backend.elearning.payment.model.EReviewReason;
import com.jayway.jsonpath.JsonPath;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Asking VNPay about payments whose result never arrived. VNPay is a fake server here. */
class PaymentReconciliationTest extends PurchaseApiTest {

    private static final LocalDateTime EXPIRY = NOW.plusMinutes(15);
    private static final int MAX_CHECKS = 7;
    private static final String SECRET = "test-secret";
    private static final String CALLBACK = "/api/v1/payments/vn-pay-callback";
    private static final List<String> SIGNED_REQUEST = List.of(
            "vnp_RequestId",
            "vnp_Version",
            "vnp_Command",
            "vnp_TmnCode",
            "vnp_TxnRef",
            "vnp_TransactionDate",
            "vnp_CreateDate",
            "vnp_IpAddr",
            "vnp_OrderInfo");
    private static final List<String> SIGNED_ANSWER = List.of(
            "vnp_ResponseId",
            "vnp_Command",
            "vnp_ResponseCode",
            "vnp_Message",
            "vnp_TmnCode",
            "vnp_TxnRef",
            "vnp_Amount",
            "vnp_BankCode",
            "vnp_PayDate",
            "vnp_TransactionNo",
            "vnp_TransactionType",
            "vnp_TransactionStatus",
            "vnp_OrderInfo",
            "vnp_PromotionCode",
            "vnp_PromotionAmount");

    /** What the fake server answers, by txn_ref. It knows no other transactions. */
    private static final Map<String, Answer> ANSWERS = new ConcurrentHashMap<>();

    private static final List<Map<String, String>> REQUESTS = new CopyOnWriteArrayList<>();
    private static final HttpServer VNPAY = createServer();

    @Autowired
    private PaymentReconciliation reconciliation;

    @Autowired
    private OrderExpiry orderExpiry;

    @FunctionalInterface
    private interface Answer {
        /** Returns null to answer with HTTP 500. */
        Map<String, String> to(Map<String, String> request) throws Exception;
    }

    @BeforeAll
    static void startServer() {
        VNPAY.start();
    }

    @AfterAll
    static void stopServer() {
        VNPAY.stop(0);
    }

    @DynamicPropertySource
    static void useFakeServer(DynamicPropertyRegistry registry) {
        registry.add(
                "payment.vnPay.queryUrl",
                () -> "http://localhost:" + VNPAY.getAddress().getPort() + "/");
    }

    @AfterEach
    void forgetPayments() {
        // Otherwise the next test would check them as well.
        transaction.executeWithoutResult(
                _ -> entityManager.createQuery("delete from Payment").executeUpdate());
        ANSWERS.clear();
        REQUESTS.clear();
    }

    // --- Paid, but the result was lost

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aLostPaymentGetsTheCourse(boolean expiredFirst) throws Exception {
        UUID order = orderWithLink();
        answer(order, "00", "00");
        setTime(EXPIRY);
        if (expiredFirst) {
            orderExpiry.closeExpiredOrders();
        }

        check();

        assertBought(order);
        assertThat(payment(order).getPayDate()).isEqualTo(Instant.parse("2027-01-10T05:10:00Z"));
        assertThat(payment(order).getResultAt()).isEqualTo(utc(EXPIRY));
        assertThat(payment(order).getBankCode()).isEqualTo("NCB");
        assertThat(payment(order).getRefundAmount()).isNull();
        orderExpiry.closeExpiredOrders();
        assertBought(order);
    }

    @Test
    void aReplacedOrderThatWasPaidGetsTheCourse() throws Exception {
        UUID old = orderWithLink();
        UUID replacement = placeOrder(null, courseId);
        answer(old, "00", "00");
        setTime(EXPIRY);

        check();

        assertBought(old);
        assertThat(order(replacement).getStatus()).isEqualTo(EOrderStatus.FAILURE);
    }

    @Test
    void anOrderCancelledByAnAdminThatWasPaidGetsTheCourse() throws Exception {
        UUID order = orderWithLink();
        sendJson(put("/api/v1/admin/orders/{id}/status", order), "{\"status\": \"FAILURE\", \"reason\": \"Phone\"}")
                .andExpect(jsonPath("$.status").value("204"));
        answer(order, "00", "00");
        setTime(EXPIRY);

        check();

        assertBought(order);
    }

    @Test
    void aSuccessAfterFailedChecksGetsTheCourse() throws Exception {
        UUID order = orderWithLink();
        ANSWERS.put(txnRef(order), _ -> null);
        setTime(EXPIRY);
        check();
        answer(order, "00", "00");

        setTime(EXPIRY.plusMinutes(10));
        check();

        assertBought(order);
        assertThat(payment(order).getCheckCount()).isEqualTo(2);
    }

    @Test
    void aSuccessWithoutATimeUsesTheTimeOfTheCheck() throws Exception {
        UUID order = orderWithLink();
        ANSWERS.put(txnRef(order), request -> sign(answer(request, "00", "00", "vnp_PayDate", "")));
        setTime(EXPIRY);

        check();

        assertBought(order);
        assertThat(payment(order).getPayDate()).isEqualTo(utc(EXPIRY));
    }

    // --- Other results

    @ParameterizedTest
    @CsvSource({"04, 20000000, REVERSED", "07, 20000000, SUSPECTED_FRAUD", "00, 100, AMOUNT_MISMATCH"})
    void aProblemIsReviewed(String status, String amount, EReviewReason reason) throws Exception {
        UUID order = orderWithLink();
        ANSWERS.put(txnRef(order), request -> sign(answer(request, "00", status, "vnp_Amount", amount)));
        setTime(EXPIRY);

        check();

        assertUnderReview(order, reason);
        assertNoMoreChecks(order, 1);
    }

    @ParameterizedTest
    @CsvSource({"00, 02", "91, ''"})
    void anUnpaidPaymentIsNotCheckedAgain(String responseCode, String status) throws Exception {
        UUID order = orderWithLink();
        answer(order, responseCode, status);
        setTime(EXPIRY);

        check();
        orderExpiry.closeExpiredOrders();

        assertExpired(order);
        assertNoMoreChecks(order, 1);
    }

    @Test
    void anUnfinishedPaymentCountsAsNotPaidAfterTheLastCheck() throws Exception {
        UUID order = orderWithLink();
        answer(order, "00", "01");
        checkUntilTheLastOne(order);

        check();

        orderExpiry.closeExpiredOrders();
        assertExpired(order);
        assertNoMoreChecks(order, MAX_CHECKS);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "HTTP 500",
                "not signed",
                "wrong signature",
                "other merchant",
                "other transaction",
                "unsigned 91",
                "code 94",
                "code 99",
                "refund status"
            })
    void aPaymentWithoutAnAnswerIsReviewedAfterTheLastCheck(String problem) throws Exception {
        UUID order = orderWithLink();
        ANSWERS.put(txnRef(order), request -> switch (problem) {
            case "HTTP 500" -> null;
            case "not signed" -> answer(request, "00", "00");
            case "wrong signature" -> {
                Map<String, String> changed = sign(answer(request, "00", "02"));
                changed.put("vnp_TransactionStatus", "00");
                yield changed;
            }
            case "other merchant" -> sign(answer(request, "00", "00", "vnp_TmnCode", "OTHERTMN"));
            case "other transaction" -> sign(answer(request, "00", "00", "vnp_TxnRef", "other"));
            case "unsigned 91" -> Map.of("vnp_ResponseCode", "91", "vnp_Message", "Not found");
            case "code 94" -> sign(answer(request, "94", ""));
            case "code 99" -> Map.of("vnp_ResponseCode", "99", "vnp_Message", "Unexpected error");
            case "refund status" -> sign(answer(request, "00", "05"));
            default -> throw new AssertionError(problem);
        });
        checkUntilTheLastOne(order);

        check();

        assertUnderReview(order, EReviewReason.NO_ANSWER);
        assertNoMoreChecks(order, MAX_CHECKS);
        assertThat(body(mockMvc.perform(get("/api/v1/admin/payments/reviews").with(ADMIN))))
                .contains(order.toString(), "NO_ANSWER");
    }

    // --- Which payments are checked, and when

    @Test
    void onlyExpiredPaymentsWithALinkAndWithoutAResultAreChecked() throws Exception {
        UUID withoutLink = placeOrder(null, courseId);
        UUID paid = orderWithLink(newCourse(200_000L));
        pay(paid, PAID);
        UUID failed = orderWithLink(newCourse(200_000L));
        pay(failed, "24");
        UUID open = orderWithLink(newCourse(200_000L));

        setTime(EXPIRY.minusNanos(1000));
        check();
        assertThat(checks(open)).isZero();

        setTime(EXPIRY);
        check();
        assertThat(checks(open)).isEqualTo(1);
        assertThat(List.of(checks(withoutLink), checks(paid), checks(failed))).containsOnly(0L);
    }

    @Test
    void checksAreTenMinutesApart() throws Exception {
        UUID order = orderWithLink();
        answer(order, "00", "01");
        setTime(EXPIRY);
        check();

        setTime(EXPIRY.plusMinutes(10).minusNanos(1000));
        check();
        assertThat(checks(order)).isEqualTo(1);

        setTime(EXPIRY.plusMinutes(10));
        check();
        assertThat(checks(order)).isEqualTo(2);
    }

    @Test
    void theRequestFindsTheTransactionOfEveryLink() throws Exception {
        UUID order = placeOrder(null, courseId);
        setTime(NOW.plusMinutes(1));
        String firstLink = body(requestPaymentLink(order));
        setTime(NOW.plusMinutes(9));
        String secondLink = body(requestPaymentLink(order));
        assertThat(List.of(firstLink, secondLink))
                .allSatisfy(link -> assertThat(link).contains("vnp_CreateDate=20270110190100&"));

        setTime(EXPIRY);
        check();

        Map<String, String> request = REQUESTS.getFirst();
        assertThat(request)
                .containsEntry("vnp_Version", "2.1.0")
                .containsEntry("vnp_Command", "querydr")
                .containsEntry("vnp_TmnCode", "TESTTMN")
                .containsEntry("vnp_TxnRef", txnRef(order))
                .containsEntry("vnp_TransactionDate", "20270110190100")
                .containsEntry("vnp_CreateDate", "20270110191500")
                .containsEntry("vnp_SecureHash", hash(SIGNED_REQUEST, request));
        assertThat(request.get("vnp_RequestId")).hasSizeBetween(1, 32);
        assertThat(request.get("vnp_OrderInfo")).matches("[0-9a-f]{32}");
    }

    // --- Slow answers and requests at once

    @Test
    void aTimeoutDoesNotStopTheOtherChecks() throws Exception {
        UUID slow = orderWithLink();
        UUID paid = orderWithLink(newCourse(200_000L));
        CountDownLatch finished = new CountDownLatch(1);
        ANSWERS.put(txnRef(slow), request -> {
            finished.await(20, TimeUnit.SECONDS);
            return sign(answer(request, "00", "00"));
        });
        answer(paid, "00", "00");
        setTime(EXPIRY);

        check();
        finished.countDown();

        assertBought(paid);
        assertThat(payment(slow).getResultAt()).isNull();
        assertThat(payment(slow).getCheckCount()).isEqualTo(1);
    }

    @Test
    void theJobDoesNotWaitAndDoesNotRunTwice() throws Exception {
        UUID order = orderWithLink();
        CountDownLatch asked = new CountDownLatch(1);
        CountDownLatch finished = new CountDownLatch(1);
        ANSWERS.put(txnRef(order), request -> {
            asked.countDown();
            finished.await(5, TimeUnit.SECONDS);
            return sign(answer(request, "00", "00"));
        });
        setTime(EXPIRY);

        reconciliation.start();
        assertThat(asked.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(payment(order).getStatus()).isEqualTo(EPaymentStatus.PENDING);
        reconciliation.start();
        finished.countDown();

        await().until(() -> payment(order).getStatus() == EPaymentStatus.COMPLETED);
        waitUntilEventsAreHandled();
        assertBought(order);
        assertThat(checks(order)).isEqualTo(1);
    }

    @Test
    void aResultThatArrivesDuringTheCheckIsKept() throws Exception {
        UUID order = orderWithLink();
        ANSWERS.put(txnRef(order), request -> {
            assertThat(notifyPayment(order, PAID)).contains("\"00\"");
            return sign(answer(request, "00", "02"));
        });
        setTime(EXPIRY);

        check();

        assertBought(order);
        assertThat(payment(order).getRefundAmount()).isNull();
        assertThat(payment(order).getCheckCount()).isZero();
    }

    @RepeatedTest(3)
    void allResultsAtOnceCountAsOnePayment() throws Exception {
        UUID order = orderWithLink();
        answer(order, "00", "00");
        setTime(EXPIRY);

        List<String> errors = errorsWhenSentAtOnce(
                () -> mockMvc.perform(paymentResult(CALLBACK, order, PAID, PAID).with(as(student, "STUDENT"))),
                () -> {
                    reconciliation.checkPayments();
                    return mockMvc.perform(get("/api/v1/orders/user").with(as(student, "STUDENT")));
                },
                () -> mockMvc.perform(paymentResult(CALLBACK, order, PAID, PAID).with(as(student, "STUDENT"))));
        waitUntilEventsAreHandled();

        assertThat(errors).containsOnlyNulls();
        assertBought(order);
        assertThat(payment(order).getRefundAmount()).isNull();
    }

    // --- Helpers

    private void check() {
        assertThatCode(reconciliation::checkPayments).doesNotThrowAnyException();
        waitUntilEventsAreHandled();
    }

    /** Leaves only the last check to do. */
    private void checkUntilTheLastOne(UUID order) {
        for (int i = 0; i < MAX_CHECKS - 1; i++) {
            setTime(EXPIRY.plusMinutes(10L * i));
            check();
        }
        assertThat(checks(order)).isEqualTo(MAX_CHECKS - 1);
        assertThat(payment(order).getResultAt()).isNull();
        assertThat(payment(order).getReviewReason()).isNull();
        setTime(EXPIRY.plusHours(1));
    }

    private void assertNoMoreChecks(UUID order, int expected) {
        setTime(EXPIRY.plusDays(1));
        check();
        assertThat(checks(order)).isEqualTo(expected);
    }

    private void assertBought(UUID order) {
        assertThat(order(order).getStatus()).isEqualTo(EOrderStatus.SUCCESS);
        assertThat(order(order).getFailureCode()).isNull();
        assertThat(payment(order).getStatus()).isEqualTo(EPaymentStatus.COMPLETED);
        assertThat(enrollments(student, courseId)).isEqualTo(1);
    }

    private void assertUnderReview(UUID order, EReviewReason reason) {
        assertThat(payment(order).getReviewReason()).isEqualTo(reason);
        assertThat(payment(order).isUnderReview()).isTrue();
        assertThat(order(order).getStatus()).isEqualTo(EOrderStatus.FAILURE);
        assertThat(order(order).getFailureCode()).isEqualTo(EFailureCode.UNDER_REVIEW);
        assertThat(enrollments(student, courseId)).isZero();
    }

    private void assertExpired(UUID order) {
        assertThat(payment(order).getStatus()).isEqualTo(EPaymentStatus.FAILED);
        assertThat(payment(order).getReviewReason()).isNull();
        assertThat(order(order).getStatus()).isEqualTo(EOrderStatus.FAILURE);
        assertThat(order(order).getFailureCode()).isEqualTo(EFailureCode.EXPIRED);
    }

    private UUID orderWithLink() throws Exception {
        return orderWithLink(courseId);
    }

    private UUID orderWithLink(Long course) throws Exception {
        UUID order = placeOrder(null, course);
        requestPaymentLink(order).andExpect(jsonPath("$.status").value("200"));
        return order;
    }

    private String txnRef(UUID order) {
        return payment(order).getTxnRef();
    }

    private long checks(UUID order) {
        String txnRef = txnRef(order);
        return REQUESTS.stream()
                .filter(request -> txnRef.equals(request.get("vnp_TxnRef")))
                .count();
    }

    // --- The fake server

    private void answer(UUID order, String responseCode, String status) {
        ANSWERS.put(txnRef(order), request -> sign(answer(request, responseCode, status)));
    }

    private static Map<String, String> answer(
            Map<String, String> request, String responseCode, String status, String... changes) {
        Map<String, String> answer = new HashMap<>(Map.of(
                "vnp_ResponseId",
                UUID.randomUUID().toString().replace("-", ""),
                "vnp_Command",
                "querydr",
                "vnp_ResponseCode",
                responseCode,
                "vnp_Message",
                "Giao dịch",
                "vnp_TmnCode",
                request.get("vnp_TmnCode"),
                "vnp_TxnRef",
                request.get("vnp_TxnRef"),
                "vnp_Amount",
                "20000000",
                "vnp_BankCode",
                "NCB",
                "vnp_PayDate",
                "20270110121000",
                "vnp_TransactionStatus",
                status));
        for (int i = 0; i < changes.length; i += 2) {
            answer.put(changes[i], changes[i + 1]);
        }
        return answer;
    }

    private static Map<String, String> sign(Map<String, String> answer) {
        answer.put("vnp_SecureHash", hash(SIGNED_ANSWER, answer));
        return answer;
    }

    private static String hash(List<String> params, Map<String, String> values) {
        return VNPayUtils.hmacSHA512(
                SECRET,
                params.stream().map(param -> values.getOrDefault(param, "")).collect(Collectors.joining("|")));
    }

    private static HttpServer createServer() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
            server.createContext("/", PaymentReconciliationTest::handle);
            return server;
        } catch (IOException exception) {
            throw new AssertionError(exception);
        }
    }

    private static void handle(HttpExchange exchange) throws IOException {
        Map<String, String> request = JsonPath.read(exchange.getRequestBody(), "$");
        REQUESTS.add(request);
        Map<String, String> answer;
        try {
            answer = ANSWERS.getOrDefault(request.get("vnp_TxnRef"), r -> sign(answer(r, "91", "")))
                    .to(request);
        } catch (Exception | AssertionError exception) {
            answer = null;
        }
        byte[] body = answer == null ? new byte[0] : toJson(answer).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(answer == null ? 500 : 200, answer == null ? -1 : body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }

    /** Sends the amount as a number, which VNPay's documentation allows. */
    private static String toJson(Map<String, String> answer) {
        Stream<String> fields = answer.entrySet().stream()
                .map(field -> "vnp_Amount".equals(field.getKey())
                        ? "\"%s\": %s".formatted(field.getKey(), field.getValue())
                        : "\"%s\": \"%s\"".formatted(field.getKey(), field.getValue()));
        return fields.collect(Collectors.joining(", ", "{", "}"));
    }
}
