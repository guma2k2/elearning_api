package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.order.internal.OrderExpiry;
import com.backend.elearning.order.internal.PurchaseEventRetry;
import com.backend.elearning.order.model.EFailureCode;
import com.backend.elearning.order.model.EOrderStatus;
import com.backend.elearning.payment.internal.PaymentRepository;
import com.backend.elearning.payment.model.EPaymentMethod;
import com.backend.elearning.payment.model.ETransactionStatus;
import com.backend.elearning.payment.model.Payment;
import com.backend.elearning.payment.model.PaymentTransaction;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** What happens to the money of a bank transfer. */
class SePayPurchaseTest extends SePayApiTest {

    @Autowired
    private OrderExpiry orderExpiry;

    @Autowired
    private PurchaseEventRetry purchaseEventRetry;

    @Autowired
    private PaymentRepository paymentRepository;

    // --- Finding the order

    @Test
    void theCodeIsFoundInChangedText() throws Exception {
        UUID order = placeOrder(null, courseId);
        String code = codeOf(order).toLowerCase();

        receive("mbvcb.77el" + code.substring(0, 4) + " " + code.substring(4) + "-CT tu 0123", PRICE);

        assertBought(order);
    }

    @Test
    void theCodeFoundBySePayIsUsedToo() throws Exception {
        UUID order = placeOrder(null, courseId);
        String json = transfer(nextId(), "", PRICE)
                .replace("\"code\": null", "\"code\": \"%s\"".formatted(codeOf(order)))
                .replace("\"content\": \"\"", "\"content\": null");

        sendWebhook(json, KEY);
        waitUntilEventsAreHandled();

        assertBought(order);
    }

    @Test
    void moneyWithoutOneKnownCodeWaitsForAnAdmin() throws Exception {
        UUID first = placeOrder(null, courseId);
        UUID second = placeOrderAs(newBuyer(), null, courseId);
        String both = codeOf(first) + " " + codeOf(second);

        List<PaymentTransaction> transactions = List.of(
                receive("chuyen tien mua khoa hoc", PRICE), receive("EL2222222222", PRICE), receive(both, PRICE));

        assertThat(waitingTransactions())
                .extracting(row -> ((Number) row.get("id")).longValue())
                .containsExactlyElementsOf(
                        transactions.stream().map(PaymentTransaction::getId).toList());
        assertThat(waitingTransactions()).allSatisfy(row -> assertThat(row).containsEntry("reason", NO_CODE));
        Map<String, Object> row = waitingTransactions().getFirst();
        assertThat(row)
                .containsEntry("provider", "SEPAY")
                .containsEntry("amount", 200_000)
                .containsEntry("content", "chuyen tien mua khoa hoc")
                .containsEntry("reference_code", transactions.getFirst().getReferenceCode())
                .containsEntry("paid_at", "2027-01-10T05:05:37Z")
                .doesNotContainKey("handled_by");
        assertThat(order(first).getStatus()).isEqualTo(EOrderStatus.PENDING);
        assertThat(order(second).getStatus()).isEqualTo(EOrderStatus.PENDING);
    }

    // --- The right amount

    @Test
    void thePaidCourseLeavesTheCart() throws Exception {
        mockMvc.perform(post("/api/v1/carts/add-to-cart/course/{id}", courseId).with(as(student, "STUDENT")));
        UUID order = placeOrder(null, courseId);

        receive(codeOf(order), PRICE);

        mockMvc.perform(get("/api/v1/carts").with(as(student, "STUDENT")))
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    @ParameterizedTest
    @ValueSource(strings = {"EXPIRED", "REPLACED", "CANCELLED_BY_ADMIN"})
    void aLateTransferStillPaysTheOrder(EFailureCode reason) throws Exception {
        UUID order = placeOrder(null, courseId);
        String code = codeOf(order);
        switch (reason) {
            case EXPIRED -> {
                setTime(NOW.plusMinutes(15));
                orderExpiry.closeExpiredOrders();
            }
            case REPLACED -> placeOrder(null, courseId);
            default ->
                sendJson(
                        put("/api/v1/admin/orders/{id}/status", order),
                        "{\"status\": \"FAILURE\", \"reason\": \"By phone\"}");
        }
        assertThat(order(order).getFailureCode()).isEqualTo(reason);

        receive(code, PRICE);

        assertBought(order);
    }

    @Test
    void moneyForAnOwnedCourseIsRefunded() throws Exception {
        UUID first = placeOrder(null, courseId);
        String code = codeOf(first);
        pay(placeOrder(null, courseId), PAID);

        receive(code, PRICE);

        assertThat(onlyRowOf("refunds", first))
                .containsEntry("method", "SEPAY")
                .containsEntry("refund_amount", 200_000);
        assertThat(enrollments(student, courseId)).isEqualTo(1);
    }

    // --- A wrong amount

    @ParameterizedTest
    @ValueSource(longs = {-1, 1})
    void aWrongAmountIsReviewed(long difference) throws Exception {
        UUID order = placeOrder(null, courseId);
        long before = revenue();

        receive(codeOf(order), PRICE + difference);

        assertUnderReview(order, PRICE + difference);
        assertThat(onlyRowOf("reviews", order)).containsEntry("result_at", "2027-01-10T12:00:00Z");
        assertThat(revenue()).isEqualTo(before);
    }

    @Test
    void shortTransfersAreAddedUpUntilTheReviewIsClosed() throws Exception {
        UUID order = placeOrder(null, courseId);
        String code = codeOf(order);
        PaymentTransaction first = receive(code, 50_000);
        PaymentTransaction second = receive(code, 150_000);
        assertUnderReview(order, 200_000);

        review(order, "CLOSE").andExpect(jsonPath("$.status").value("204"));
        assertThat(order(order).getFailureCode()).isEqualTo(EFailureCode.PAYMENT_FAILED);
        assertThat(statusOf(first)).isEqualTo(ETransactionStatus.CLOSED);
        assertThat(statusOf(second)).isEqualTo(ETransactionStatus.CLOSED);

        receive(code, 70_000);
        assertUnderReview(order, 70_000);
        assertThat(payment(order).getReviewedBy()).isNull();
    }

    @Test
    void anAcceptedReviewCompletesTheOrder() throws Exception {
        UUID order = placeOrder(null, courseId);
        PaymentTransaction transfer = receive(codeOf(order), PRICE + 50_000);
        long before = revenue();

        review(order, "ACCEPT").andExpect(jsonPath("$.status").value("204"));

        assertBought(order);
        assertThat(statusOf(transfer)).isEqualTo(ETransactionStatus.APPLIED);
        assertThat(payment(order).getMethod()).isEqualTo(EPaymentMethod.SEPAY);
        assertThat(payment(order).getReviewedBy()).isEqualTo(adminId);
        assertThat(revenue() - before).isEqualTo(PRICE);
        assertThat(waitingTransactions()).isEmpty();
    }

    @Test
    void aFullTransferAfterAShortOneMakesTheShortOneExtra() throws Exception {
        UUID order = placeOrder(null, courseId);
        String code = codeOf(order);
        PaymentTransaction shortOne = receive(code, 50_000);

        receive(code, PRICE);

        assertBought(order);
        assertExtraMoney(order, shortOne.getProviderTransactionId(), 50_000);
        assertThat(adminList("reviews")).noneMatch(row -> order.toString().equals(row.get("order_id")));
    }

    // --- Paid twice

    @Test
    void aSecondTransferIsExtraMoney() throws Exception {
        UUID order = placeOrder(null, courseId);
        String code = codeOf(order);
        receive(code, PRICE);
        long before = revenue();

        PaymentTransaction second = receive(code, PRICE);

        assertBought(order);
        assertExtraMoney(order, second.getProviderTransactionId(), PRICE);
        assertThat(revenue()).isEqualTo(before);
    }

    @Test
    void aTransferAfterVnPayIsExtraMoney() throws Exception {
        UUID order = placeOrder(null, courseId);
        String code = codeOf(order);
        pay(order, PAID);

        PaymentTransaction transfer = receive(code, PRICE);

        assertBought(order);
        assertThat(payment(order).getMethod()).isEqualTo(EPaymentMethod.VNPAY);
        assertExtraMoney(order, transfer.getProviderTransactionId(), PRICE);
    }

    @Test
    void aVnPayPaymentAfterATransferIsExtraMoney() throws Exception {
        UUID order = placeOrder(null, courseId);
        requestPaymentLink(order);
        receive(codeOf(order), PRICE);

        assertThat(notifyPayment(order, PAID)).contains("\"02\"");
        assertThat(notifyPayment(order, PAID)).contains("\"02\"");
        mockMvc.perform(paymentResult("/api/v1/payments/vn-pay-callback", order, PAID, PAID)
                        .with(as(student, "STUDENT")))
                .andExpect(jsonPath("$.status").value("200"));
        waitUntilEventsAreHandled();

        assertBought(order);
        assertThat(payment(order).getMethod()).isEqualTo(EPaymentMethod.SEPAY);
        assertThat(waitingTransactions()).hasSize(1);
        assertThat(waitingTransactions().getFirst())
                .containsEntry("provider", "VNPAY")
                .containsEntry("reason", ALREADY_PAID)
                .containsEntry("amount", 200_000)
                .containsEntry("reference_code", BANK_TRAN_NO)
                .containsEntry("order_id", order.toString());
    }

    @Test
    void aRepeatedVnPayResultIsNoExtraMoney() throws Exception {
        UUID order = placeOrder(null, courseId);
        pay(order, PAID);
        pay(order, PAID);

        assertThat(waitingTransactions()).isEmpty();
    }

    // --- Checks with VNPay

    @ParameterizedTest
    @CsvSource({"91, , 0", "00, 00, 1", "00, 07, 0", "00, 02, 0"})
    void vnPayIsStillAskedAboutAnOrderPaidByTransfer(String responseCode, String status, int extra) throws Exception {
        UUID order = placeOrder(null, courseId);
        requestPaymentLink(order);
        receive(codeOf(order), PRICE);
        assertThat(isAskedAbout(order)).isTrue();

        paymentService.applyCheck(payment(order).getId(), answer(order, responseCode, status));
        waitUntilEventsAreHandled();

        assertThat(isAskedAbout(order)).isFalse();
        assertBought(order);
        assertThat(waitingTransactions()).hasSize(extra);
    }

    @Test
    void noAnswerFromVnPayDoesNotChangeAPaidOrder() throws Exception {
        UUID order = placeOrder(null, courseId);
        requestPaymentLink(order);
        receive(codeOf(order), PRICE);

        for (int i = 0; i < 7; i++) {
            paymentService.applyCheck(payment(order).getId(), Map.of());
        }
        waitUntilEventsAreHandled();

        assertThat(isAskedAbout(order)).isFalse();
        assertBought(order);
        assertThat(adminList("reviews")).noneMatch(row -> order.toString().equals(row.get("order_id")));
    }

    @Test
    void aSuspiciousVnPayResultReopensAReviewThatWasClosedForATransfer() throws Exception {
        UUID order = placeOrder(null, courseId);
        requestPaymentLink(order);
        receive(codeOf(order), 50_000);
        review(order, "CLOSE");

        pay(order, "07");

        assertThat(order(order).getFailureCode()).isEqualTo(EFailureCode.UNDER_REVIEW);
        assertThat(onlyRowOf("reviews", order))
                .containsEntry("method", "VNPAY")
                .containsEntry("reason", "SUSPECTED_FRAUD");
    }

    @Test
    void aReviewKeepsItsFirstReasonAndStopsTheChecks() throws Exception {
        UUID order = placeOrder(null, courseId);
        requestPaymentLink(order);
        receive(codeOf(order), 50_000);

        paymentService.applyCheck(payment(order).getId(), answer(order, "00", "07"));

        assertUnderReview(order, 50_000);
        assertThat(isAskedAbout(order)).isFalse();
    }

    private boolean isAskedAbout(UUID order) {
        return paymentRepository.findWithoutResult(utc(NOW.plusDays(1)), utc(NOW.plusDays(1))).stream()
                .map(Payment::getOrderId)
                .anyMatch(order::equals);
    }

    private Map<String, String> answer(UUID order, String responseCode, String status) {
        return status == null
                ? Map.of("vnp_ResponseCode", responseCode)
                : Map.of(
                        "vnp_ResponseCode",
                        responseCode,
                        "vnp_TransactionStatus",
                        status,
                        "vnp_Amount",
                        String.valueOf(payment(order).getAmount() * 100),
                        "vnp_TransactionNo",
                        String.valueOf(nextId()));
    }

    // --- Failures

    @Test
    void aFailedStepIsRetried() throws Exception {
        UUID order = placeOrder(null, courseId);
        PaymentTransaction transfer = receiveWhileBlocked(codeOf(order));
        assertThat(waitingTransactions()).isEmpty();

        setTime(NOW.plusMinutes(16));
        assertThat(waitingTransactions()).hasSize(1);
        assertThat(waitingTransactions().getFirst())
                .containsEntry("id", transfer.getId().intValue())
                .containsEntry("reason", "PROCESSING_FAILED");

        allowEverything();
        purchaseEventRetry.retryFailedEvents();
        waitUntilEventsAreHandled();

        assertBought(order);
        assertThat(waitingTransactions()).isEmpty();
    }

    @RepeatedTest(3)
    void moneyAssignedDuringARetryIsUsedOnce() throws Exception {
        UUID order = placeOrder(null, courseId);
        PaymentTransaction transfer = receiveWhileBlocked(codeOf(order));
        allowEverything();
        setTime(NOW.plusMinutes(16));

        List<String> errors = errorsWhenSentAtOnce(() -> assign(transfer.getId(), order), () -> {
            purchaseEventRetry.retryFailedEvents();
            return orderStatus(order, student);
        });
        waitUntilEventsAreHandled();

        assertThat(errors.getFirst()).isIn(null, ErrorCode.TRANSACTION_NOT_FOUND.getCode());
        assertBought(order);
        assertThat(statusOf(transfer)).isEqualTo(ETransactionStatus.APPLIED);
        assertThat(countTransactions()).isEqualTo(1);
    }

    /** Saves the transfer, but the next step fails. */
    private PaymentTransaction receiveWhileBlocked(String content) throws Exception {
        execute("alter table payment_transaction add constraint blocked check (status = 'RECEIVED') not valid");
        long id = notifyTransfer(content, PRICE);
        waitForFailedEvent();
        return transactionOf(id);
    }

    // --- Decisions of admins

    @Test
    void anAdminAssignsMoneyToAnOrder() throws Exception {
        UUID order = placeOrder(null, courseId);
        PaymentTransaction transfer = receive("quen ma", PRICE);

        assign(transfer.getId(), order).andExpect(jsonPath("$.status").value("204"));
        waitUntilEventsAreHandled();

        assertBought(order);
        assertThat(payment(order).getMethod()).isEqualTo(EPaymentMethod.SEPAY);
        assertThat(statusOf(transfer)).isEqualTo(ETransactionStatus.APPLIED);
        assertThat(reload(transfer).getReason()).isNull();
        assertThat(reload(transfer).getHandledBy()).isEqualTo(adminId);
        expectError(assign(transfer.getId(), order), "400", ErrorCode.TRANSACTION_NOT_FOUND);
    }

    @Test
    void anAssignedWrongAmountIsReviewed() throws Exception {
        UUID order = placeOrder(null, courseId);
        PaymentTransaction transfer = receive("quen ma", 50_000);

        assign(transfer.getId(), order).andExpect(jsonPath("$.status").value("204"));
        waitUntilEventsAreHandled();

        assertUnderReview(order, 50_000);
        assertThat(waitingTransactions()).isEmpty();
    }

    @Test
    void moneyCannotBeAssignedToAPaidOrUnknownOrder() throws Exception {
        UUID paid = placeOrder(null, courseId);
        pay(paid, PAID);
        PaymentTransaction transfer = receive("quen ma", PRICE);

        expectError(assign(transfer.getId(), paid), "400", ErrorCode.PAYMENT_ALREADY_PROCESSED);
        expectError(assign(transfer.getId(), UUID.randomUUID()), "400", ErrorCode.PAYMENT_NOT_FOUND);

        assertThat(statusOf(transfer)).isEqualTo(ETransactionStatus.UNMATCHED);
        assertThat(reload(transfer).getHandledBy()).isNull();
    }

    @Test
    void invalidDecisionsAreRefused() throws Exception {
        UUID order = placeOrder(null, courseId);
        String code = codeOf(order);
        receive(code, PRICE);
        PaymentTransaction extra = receive(code, PRICE);

        expectError(decideTransaction(extra.getId(), "{}"), "400", ErrorCode.BAD_REQUEST);
        expectError(decideTransaction(extra.getId(), "{\"decision\": \"ASSIGN\"}"), "400", ErrorCode.BAD_REQUEST);
        expectError(assign(extra.getId(), order), "400", ErrorCode.BAD_REQUEST);
        assertExtraMoney(order, extra.getProviderTransactionId(), PRICE);

        close(extra.getId()).andExpect(jsonPath("$.status").value("204"));
        assertThat(statusOf(extra)).isEqualTo(ETransactionStatus.CLOSED);
        assertThat(reload(extra).getHandledBy()).isEqualTo(adminId);
        assertThat(waitingTransactions()).isEmpty();
        assertBought(order);

        ResultActions again = close(extra.getId());
        expectError(again, "400", ErrorCode.TRANSACTION_NOT_FOUND);
        again.andExpect(jsonPath("$.message").value("Transaction %d not found".formatted(extra.getId())));
        expectError(close(UNKNOWN_ID), "400", ErrorCode.TRANSACTION_NOT_FOUND);
    }

    @ParameterizedTest
    @ValueSource(strings = {"STUDENT", "INSTRUCTOR"})
    void onlyAdminsSeeTheTransactions(String role) throws Exception {
        PaymentTransaction transfer = receive("quen ma", PRICE);

        for (RequestPostProcessor caller : List.of(as(student, role), anonymous())) {
            boolean known = caller != null && !caller.getClass().getSimpleName().startsWith("Anonymous");
            for (var request : List.of(
                    get(TRANSACTIONS),
                    put(TRANSACTIONS + "/{id}", transfer.getId())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"decision\": \"CLOSE\"}"))) {
                expectError(
                        mockMvc.perform(request.with(caller)),
                        known ? "403" : "401",
                        known ? ErrorCode.UNAUTHORIZED : ErrorCode.UNAUTHENTICATED);
            }
        }
        assertThat(statusOf(transfer)).isEqualTo(ETransactionStatus.UNMATCHED);
    }

    // --- Requests at once

    @RepeatedTest(5)
    void bothGatewaysAtOnceCompleteTheOrderOnce() throws Exception {
        UUID order = placeOrder(null, courseId);
        String json = transfer(nextId(), codeOf(order), PRICE);
        long before = revenue();

        runAtOnce(() -> sendWebhook(json, KEY), () -> notifyPayment(order, PAID));
        waitUntilEventsAreHandled();

        assertBought(order);
        assertThat(revenue() - before).isEqualTo(PRICE);
        assertThat(waitingTransactions()).hasSize(1);
        assertThat(waitingTransactions().getFirst()).containsEntry("reason", ALREADY_PAID);
    }

    @RepeatedTest(5)
    void moneyWinsAgainstExpiryAndCancellation() throws Exception {
        UUID order = placeOrder(null, courseId);
        String json = transfer(nextId(), codeOf(order), PRICE);
        setTime(NOW.plusMinutes(15));

        runAtOnce(
                () -> sendWebhook(json, KEY),
                () -> {
                    orderExpiry.closeExpiredOrders();
                    return null;
                },
                () -> sendJson(
                        put("/api/v1/admin/orders/{id}/status", order),
                        "{\"status\": \"FAILURE\", \"reason\": \"By phone\"}"));
        waitUntilEventsAreHandled();

        assertBought(order);
    }

    @RepeatedTest(3)
    void onlyOneOfTwoAdminsHandlesATransaction() throws Exception {
        UUID order = placeOrder(null, courseId);
        PaymentTransaction transfer = receive("quen ma", PRICE);

        List<String> errors =
                errorsWhenSentAtOnce(() -> assign(transfer.getId(), order), () -> close(transfer.getId()));
        waitUntilEventsAreHandled();

        assertThat(errors).containsExactlyInAnyOrder(null, ErrorCode.TRANSACTION_NOT_FOUND.getCode());
        boolean assigned = errors.getFirst() == null;
        assertThat(statusOf(transfer)).isEqualTo(assigned ? ETransactionStatus.APPLIED : ETransactionStatus.CLOSED);
        assertThat(order(order).getStatus()).isEqualTo(assigned ? EOrderStatus.SUCCESS : EOrderStatus.PENDING);
    }

    // --- Helpers

    @SafeVarargs
    private static void runAtOnce(Callable<Object>... actions) throws Exception {
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (var result : executor.invokeAll(List.of(actions))) {
                result.get();
            }
        }
    }

    private String newBuyer() {
        String buyer = student;
        Long course = courseId;
        createCourse();
        String other = otherStudent;
        student = buyer;
        courseId = course;
        return other;
    }

    private PaymentTransaction reload(PaymentTransaction transfer) {
        return transactionOf(Long.parseLong(transfer.getProviderTransactionId()));
    }

    private ETransactionStatus statusOf(PaymentTransaction transfer) {
        return reload(transfer).getStatus();
    }

    private void assertExtraMoney(UUID order, String providerId, long amount) throws Exception {
        List<Map<String, Object>> rows = waitingTransactions();
        assertThat(rows).hasSize(1);
        assertThat(rows.getFirst())
                .containsEntry("reason", ALREADY_PAID)
                .containsEntry("amount", (int) amount)
                .containsEntry("order_id", order.toString())
                .containsEntry("reference_code", "FT" + providerId);
    }
}
