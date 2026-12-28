package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.order.internal.OrderExpiry;
import com.backend.elearning.order.model.EFailureCode;
import com.backend.elearning.order.model.EOrderStatus;
import com.backend.elearning.payment.model.EPaymentStatus;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** How admins cancel an order, and what students and admins see when an order failed. */
class OrderFailureTest extends PurchaseApiTest {

    private static final String MY_ORDERS = "/api/v1/orders/user";
    private static final String ALL_ORDERS = "/api/v1/admin/orders/paging";
    private static final String STATUS = "/api/v1/admin/orders/{id}/status";
    private static final String NOTE = "Asked by phone";

    @Autowired
    private OrderExpiry orderExpiry;

    // --- Cancelling

    @Test
    void aCancelledOrderCannotBePaidAnyMore() throws Exception {
        UUID order = placeOrder(null, courseId);

        cancel(order).andExpect(jsonPath("$.status").value("204"));

        assertThat(order(order).getStatus()).isEqualTo(EOrderStatus.FAILURE);
        assertThat(payment(order).getStatus()).isEqualTo(EPaymentStatus.FAILED);
        assertShown(order, "FAILURE", EFailureCode.CANCELLED_BY_ADMIN, NOTE);
        expectError(requestPaymentLink(order), "400", ErrorCode.PAYMENT_ALREADY_PROCESSED);
    }

    @ParameterizedTest
    @EnumSource(EOrderStatus.class)
    void noOtherChangeIsAllowed(EOrderStatus target) throws Exception {
        UUID paid = placeOrder(null, courseId);
        pay(paid, PAID);
        Long second = newCourse(100_000L);
        UUID failed = placeOrder(null, second);
        cancel(failed);
        UUID pending = placeOrder(null, second);

        expectRefused(paid, "SUCCESS", target);
        expectRefused(failed, "FAILURE", target);
        if (target != EOrderStatus.FAILURE) {
            expectRefused(pending, "PENDING", target);
        }

        assertThat(order(paid).getStatus()).isEqualTo(EOrderStatus.SUCCESS);
        assertThat(order(failed).getStatus()).isEqualTo(EOrderStatus.FAILURE);
        assertThat(order(pending).getStatus()).isEqualTo(EOrderStatus.PENDING);
        assertThat(payment(pending).getStatus()).isEqualTo(EPaymentStatus.PENDING);
    }

    @Test
    void anOrderWhoseMoneyHasArrivedCannotBeCancelled() throws Exception {
        UUID order = placeOrder(null, courseId);
        // The moment between the payment and the event that completes the order.
        transaction.executeWithoutResult(_ -> payment(order).setStatus(EPaymentStatus.COMPLETED));

        expectError(cancel(order), "400", ErrorCode.INVALID_ORDER_STATUS);

        assertThat(order(order).getStatus()).isEqualTo(EOrderStatus.PENDING);
        assertThat(payment(order).getStatus()).isEqualTo(EPaymentStatus.COMPLETED);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{\"reason\": \"No status\"}",
                "{\"status\": \"FAILURE\"}",
                "{\"status\": \"FAILURE\", \"reason\": \"  \"}"
            })
    void statusAndReasonAreRequired(String json) throws Exception {
        UUID order = placeOrder(null, courseId);

        expectError(sendJson(put(STATUS, order), json), "400", ErrorCode.BAD_REQUEST);

        assertThat(order(order).getStatus()).isEqualTo(EOrderStatus.PENDING);
    }

    @Test
    void theReasonHasAtMost255Characters() throws Exception {
        UUID order = placeOrder(null, courseId);

        expectError(change(order, EOrderStatus.FAILURE, "a".repeat(256)), "400", ErrorCode.BAD_REQUEST);
        change(order, EOrderStatus.FAILURE, "a".repeat(255))
                .andExpect(jsonPath("$.status").value("204"));
    }

    @Test
    void moneyThatArrivesAfterTheCancellationBuysTheCourse() throws Exception {
        UUID order = placeOrder(null, courseId);
        cancel(order);

        pay(order, PAID);

        assertShown(order, "SUCCESS", null, null);
        assertThat(enrollments(student, courseId)).isEqualTo(1);
    }

    @RepeatedTest(5)
    void moneyThatArrivesDuringTheCancellationBuysTheCourse() throws Exception {
        UUID order = placeOrder(null, courseId);

        List<String> errors = errorsWhenSentAtOnce(
                () -> cancel(order),
                () -> mockMvc.perform(paymentResult("/api/v1/payments/vn-pay-callback", order, PAID, PAID)
                        .with(as(student, "STUDENT"))));
        waitUntilEventsAreHandled();

        assertThat(errors.getFirst()).isIn(null, ErrorCode.INVALID_ORDER_STATUS.getCode());
        assertThat(errors.getLast()).isNull();
        assertThat(order(order).getStatus()).isEqualTo(EOrderStatus.SUCCESS);
        assertThat(order(order).getFailureCode()).isNull();
        assertThat(enrollments(student, courseId)).isEqualTo(1);
    }

    // --- Why an order failed

    @Test
    void anOpenOrderHasNoFailureCode() throws Exception {
        assertShown(placeOrder(null, courseId), "PENDING", null, null);
    }

    @Test
    void aFailedPayment() throws Exception {
        UUID order = placeOrder(null, courseId);
        pay(order, "24");
        assertShown(order, "FAILURE", EFailureCode.PAYMENT_FAILED, "Transaction unsuccessful");
    }

    @Test
    void anExpiredOrder_untilItIsPaidLate() throws Exception {
        UUID order = placeOrder(null, courseId);
        setTime(NOW.plusMinutes(15));
        orderExpiry.closeExpiredOrders();
        assertShown(order, "FAILURE", EFailureCode.EXPIRED, "Expired");

        pay(order, PAID);
        assertShown(order, "SUCCESS", null, null);
    }

    @Test
    void anExpiredOrderWithASuspiciousPayment() throws Exception {
        UUID order = placeOrder(null, courseId);
        setTime(NOW.plusMinutes(15));
        orderExpiry.closeExpiredOrders();

        pay(order, "07");

        assertShown(order, "FAILURE", EFailureCode.UNDER_REVIEW, "Expired");
    }

    @Test
    void aReplacedOrder() throws Exception {
        UUID order = placeOrder(null, courseId);
        UUID replacement = placeOrder(null, courseId);
        assertShown(order, "FAILURE", EFailureCode.REPLACED, "Replaced by order " + replacement);
    }

    // --- Finding orders

    @Test
    void adminsCanSearchWithAndWithoutAPeriod() throws Exception {
        UUID order = placeOrder(null, courseId);
        String createdAt = order(order).getCreatedAt().toString().substring(0, 19);

        for (MockHttpServletRequestBuilder search : List.of(
                get(ALL_ORDERS),
                get(ALL_ORDERS).param("from", createdAt).param("to", createdAt),
                get(ALL_ORDERS).param("status", "PENDING"),
                get(ALL_ORDERS)
                        .param("status", "PENDING")
                        .param("from", createdAt)
                        .param("to", createdAt),
                get(ALL_ORDERS).param("orderId", order.toString()),
                get(ALL_ORDERS)
                        .param("orderId", order.toString())
                        .param("from", createdAt)
                        .param("to", createdAt),
                get(ALL_ORDERS).param("orderId", order.toString()).param("status", "PENDING"))) {
            assertThat(find(search.param("pageSize", "10000").with(ADMIN), "$.data.content", order))
                    .containsEntry("status", "PENDING");
        }
        mockMvc.perform(get(ALL_ORDERS)
                        .param("orderId", order.toString())
                        .param("to", "2020-01-01T00:00")
                        .with(ADMIN))
                .andExpect(jsonPath("$.data.total_elements").value(0));
    }

    // --- Helpers

    private ResultActions cancel(UUID order) throws Exception {
        return change(order, EOrderStatus.FAILURE, NOTE);
    }

    private ResultActions change(UUID order, EOrderStatus status, String reason) throws Exception {
        return sendJson(put(STATUS, order), "{\"status\": \"%s\", \"reason\": \"%s\"}".formatted(status, reason));
    }

    private void expectRefused(UUID order, String current, EOrderStatus target) throws Exception {
        ResultActions result = change(order, target, NOTE);
        expectError(result, "400", ErrorCode.INVALID_ORDER_STATUS);
        result.andExpect(
                jsonPath("$.message").value("Order %s cannot change from %s to %s".formatted(order, current, target)));
    }

    /** Checks all 3 APIs that list orders. Only admins get the reason. */
    private void assertShown(UUID order, String status, EFailureCode failureCode, String reason) throws Exception {
        String code = failureCode == null ? null : failureCode.name();
        for (String url : List.of(MY_ORDERS, MY_ORDERS + "/status/" + status)) {
            assertThat(find(get(url).with(as(student, "STUDENT")), "$.data", order))
                    .containsEntry("status", status)
                    .containsEntry("failure_code", code)
                    .doesNotContainKey("reason_failed");
        }
        assertThat(find(get(ALL_ORDERS).param("pageSize", "10000").with(ADMIN), "$.data.content", order))
                .containsEntry("status", status)
                .containsEntry("failure_code", code)
                .containsEntry("reason_failed", reason);
    }

    private Map<String, Object> find(MockHttpServletRequestBuilder request, String path, UUID order) throws Exception {
        return JsonPath.<List<Map<String, Object>>>read(body(mockMvc.perform(request)), path).stream()
                .filter(found -> order.toString().equals(found.get("id")))
                .findFirst()
                .orElseThrow();
    }
}
