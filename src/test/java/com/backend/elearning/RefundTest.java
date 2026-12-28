package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.payment.model.EPaymentStatus;
import com.backend.elearning.payment.model.Payment;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Checks that admins, and only they, can see and close the refunds. */
class RefundTest extends CourseApiTest {

    private static final String REFUNDS = "/api/v1/admin/payments/refunds";
    private static final String REFUNDED = "/api/v1/admin/payments/{id}/refunded";
    private static final UUID ORDER_ID = UUID.randomUUID();
    private static final Instant PAY_DATE = Instant.parse("2026-12-25T10:15:00Z");

    @Test
    void adminSeesWaitingRefunds_oldestFirst() throws Exception {
        UUID newer = savePayment(200_000L, PAY_DATE.plus(1, ChronoUnit.DAYS));
        UUID older = savePayment(180_000L, PAY_DATE);
        savePayment(null, PAY_DATE);

        String own = "$.data.content[?(@.student_email == '%s')]".formatted(otherStudent);
        listRefunds(as("admin", "ADMIN"), 1000)
                .andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath(own + ".payment_id").value(contains(older.toString(), newer.toString())))
                .andExpect(jsonPath(own + ".refund_amount").value(contains(180_000, 200_000)))
                .andExpect(jsonPath(own + ".amount").value(contains(500_000, 500_000)))
                .andExpect(jsonPath(own + ".order_id").value(contains(ORDER_ID.toString(), ORDER_ID.toString())))
                .andExpect(jsonPath(own + ".bank_tran_no").value(contains("VNP123", "VNP123")))
                .andExpect(jsonPath(own + ".pay_date").value(contains("2026-12-25T10:15:00Z", "2026-12-26T10:15:00Z")));
        listRefunds(as("admin", "ADMIN"), 1)
                .andExpect(jsonPath("$.data.content.length()").value(1))
                .andExpect(jsonPath("$.data.total_elements").value(greaterThanOrEqualTo(2)));
    }

    @Test
    void refundedPaymentLeavesTheListAndKeepsItsFirstDate() throws Exception {
        UUID payment = savePayment(200_000L, PAY_DATE);

        markRefunded(payment, as("admin", "ADMIN"))
                .andExpect(jsonPath("$.status").value("204"));
        Instant firstDate = refundedAt(payment);
        markRefunded(payment, as("admin", "ADMIN"))
                .andExpect(jsonPath("$.status").value("204"));

        assertThat(firstDate).isNotNull();
        assertThat(refundedAt(payment)).isEqualTo(firstDate);
        listRefunds(as("admin", "ADMIN"), 1000)
                .andExpect(jsonPath("$.data.content[?(@.payment_id == '%s')]".formatted(payment))
                        .isEmpty());
    }

    @Test
    void onlyAPaymentWithARefundCanBeMarked() throws Exception {
        UUID payment = savePayment(null, PAY_DATE);

        expectError(markRefunded(payment, as("admin", "ADMIN")), "400", "payment_not_refundable");
        expectError(markRefunded(UUID.randomUUID(), as("admin", "ADMIN")), "400", ErrorCode.PAYMENT_NOT_FOUND);

        assertThat(refundedAt(payment)).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"STUDENT", "INSTRUCTOR"})
    void othersAreRefused(String role) throws Exception {
        UUID payment = savePayment(200_000L, PAY_DATE);

        expectError(listRefunds(as(otherStudent, role), 1), "403", ErrorCode.UNAUTHORIZED);
        expectError(markRefunded(payment, as(otherStudent, role)), "403", ErrorCode.UNAUTHORIZED);
        expectError(listRefunds(anonymous(), 1), "401", ErrorCode.UNAUTHENTICATED);
        expectError(markRefunded(payment, anonymous()), "401", ErrorCode.UNAUTHENTICATED);

        assertThat(refundedAt(payment)).isNull();
    }

    private ResultActions listRefunds(RequestPostProcessor caller, int pageSize) throws Exception {
        return mockMvc.perform(
                get(REFUNDS).param("pageSize", String.valueOf(pageSize)).with(caller));
    }

    private ResultActions markRefunded(UUID paymentId, RequestPostProcessor caller) throws Exception {
        return mockMvc.perform(put(REFUNDED, paymentId).with(caller));
    }

    private Instant refundedAt(UUID paymentId) {
        return entityManager.find(Payment.class, paymentId).getRefundedAt();
    }

    private UUID savePayment(Long refundAmount, Instant payDate) {
        return transaction.execute(_ -> {
            Payment payment = Payment.builder()
                    .orderId(ORDER_ID)
                    .studentId(findStudent(otherStudent).getId())
                    .amount(500_000L)
                    .refundAmount(refundAmount)
                    .bankTranNo("VNP123")
                    .payDate(payDate)
                    .status(EPaymentStatus.COMPLETED)
                    .txnRef(UUID.randomUUID().toString())
                    .build();
            entityManager.persist(payment);
            return payment.getId();
        });
    }
}
