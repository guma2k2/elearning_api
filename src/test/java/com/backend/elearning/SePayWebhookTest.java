package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.order.model.EFailureCode;
import com.backend.elearning.order.model.EOrderStatus;
import com.backend.elearning.payment.model.EPaymentMethod;
import com.backend.elearning.payment.model.ETransactionStatus;
import com.backend.elearning.payment.model.Payment;
import com.backend.elearning.payment.model.PaymentTransaction;
import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** QR codes, and what SePay's webhook answers. */
@ExtendWith(OutputCaptureExtension.class)
class SePayWebhookTest extends SePayApiTest {

    private static final String REFUSED = "{\"success\":false}";

    // --- QR codes

    @Test
    void theQrCodeHoldsEverythingForTheTransfer() throws Exception {
        UUID order = placeOrder(null, courseId);

        String response = body(requestQr(order));

        String code = JsonPath.read(response, "$.data.content");
        assertThat(code).matches("EL[2-9A-HJ-NP-Z]{10}");
        assertThat(JsonPath.<String>read(response, "$.data.qr_url"))
                .isEqualTo("https://vietqr.app/img?acc=0123499999&bank=TPBank&amount=200000&des=" + code);
        assertThat(JsonPath.<String>read(response, "$.data.bank")).isEqualTo("TPBank");
        assertThat(JsonPath.<String>read(response, "$.data.account_number")).isEqualTo("0123499999");
        assertThat(JsonPath.<String>read(response, "$.data.account_name")).isEqualTo("NGUYEN VAN A");
        assertThat(JsonPath.<Integer>read(response, "$.data.amount")).isEqualTo(200_000);
        assertThat(JsonPath.<String>read(response, "$.data.expires_at")).isEqualTo("2027-01-10T12:15:00Z");
        assertThat(codeOf(order)).isEqualTo(code);
    }

    @RepeatedTest(3)
    void twoRequestsAtOnceGetTheSameCode() throws Exception {
        UUID order = placeOrder(null, courseId);

        Set<String> codes = new HashSet<>();
        for (ResultActions response : sendAtOnce(() -> requestQr(order), () -> requestQr(order))) {
            codes.add(JsonPath.read(body(response), "$.data.content"));
        }

        assertThat(codes).containsExactly(payment(order).getPaymentCode());
    }

    @Test
    void onlyAnOpenOrderOfTheStudentGetsAQrCode() throws Exception {
        UUID order = placeOrder(null, courseId);
        expectError(requestQrAs(enrolledStudent, order.toString()), "400", ErrorCode.PAYMENT_NOT_FOUND);
        expectError(requestQrAs(student, UUID.randomUUID().toString()), "400", ErrorCode.PAYMENT_NOT_FOUND);
        expectError(
                mockMvc.perform(post("/api/v1/payments/sepay")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
                        .with(as(student, "STUDENT"))),
                "400",
                ErrorCode.BAD_REQUEST);

        setTime(NOW.plusMinutes(15));
        expectError(requestQr(order), "400", ErrorCode.ORDER_EXPIRED);
        pay(order, PAID);
        expectError(requestQr(order), "400", ErrorCode.PAYMENT_ALREADY_PROCESSED);
        assertThat(payment(order).getPaymentCode()).isNull();
    }

    private ResultActions requestQrAs(String caller, String order) throws Exception {
        return mockMvc.perform(post("/api/v1/payments/sepay")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"order_id\": \"%s\"}".formatted(order))
                .with(as(caller, "STUDENT")));
    }

    // --- Webhook

    @ParameterizedTest
    @NullSource
    @ValueSource(
            strings = {"Apikey wrong", "Apikey ", "test-sepay-key", "Bearer test-sepay-key", "apikey test-sepay-key"})
    void aWrongKeyIsRefused(String authorization) throws Exception {
        for (String json : List.of(transfer(nextId(), "hello", PRICE), "{broken")) {
            sendWebhook(json, authorization)
                    .andExpect(status().isUnauthorized())
                    .andExpect(content().string(REFUSED));
        }

        assertThat(countTransactions()).isZero();
    }

    @Test
    void theTransferIsSavedAndPaysTheOrder(CapturedOutput output) throws Exception {
        UUID order = placeOrder(null, courseId);
        String code = codeOf(order);
        long before = revenue();

        PaymentTransaction transaction = receive(code + " chuyen tien", PRICE);

        assertThat(transaction.getProvider()).isEqualTo(EPaymentMethod.SEPAY);
        assertThat(transaction.getAmount()).isEqualTo(PRICE);
        assertThat(transaction.getContent()).isEqualTo(code + " chuyen tien");
        assertThat(transaction.getReferenceCode()).isEqualTo("FT" + transaction.getProviderTransactionId());
        assertThat(transaction.getPaidAt()).isEqualTo(Instant.parse("2027-01-10T05:05:37Z"));
        assertThat(transaction.getReceivedAt()).isEqualTo(utc(NOW));
        assertThat(transaction.getStatus()).isEqualTo(ETransactionStatus.APPLIED);
        Payment payment = payment(order);
        assertThat(transaction.getPayment().getId()).isEqualTo(payment.getId());
        assertThat(payment.getMethod()).isEqualTo(EPaymentMethod.SEPAY);
        assertThat(payment.getPayDate()).isEqualTo(transaction.getPaidAt());
        assertThat(payment.getBankTranNo()).isEqualTo(transaction.getReferenceCode());
        assertBought(order);
        assertThat(revenue() - before).isEqualTo(PRICE);
        assertThat(waitingTransactions()).isEmpty();
        assertThat(output).doesNotContain("test-sepay-key");
    }

    @RepeatedTest(3)
    void aRepeatedWebhookChangesNothing() throws Exception {
        UUID order = placeOrder(null, courseId);
        String json = transfer(nextId(), codeOf(order), PRICE);

        for (ResultActions response : sendAtOnce(() -> sendWebhook(json, KEY), () -> sendWebhook(json, KEY))) {
            response.andExpect(status().isOk()).andExpect(content().string(SAVED));
        }
        waitUntilEventsAreHandled();
        sendWebhook(json, KEY).andExpect(status().isOk()).andExpect(content().string(SAVED));
        waitUntilEventsAreHandled();

        assertThat(countTransactions()).isEqualTo(1);
        assertBought(order);
        assertThat(waitingTransactions()).isEmpty();
    }

    @Test
    void otherMoneyIsNotSaved() throws Exception {
        String json = transfer(nextId(), "hello", PRICE);

        for (String other : List.of(
                json.replace("\"transferType\": \"in\"", "\"transferType\": \"out\""),
                json.replace("0123499999", "999"))) {
            sendWebhook(other, KEY)
                    .andExpect(status().isOk())
                    .andExpect(content().string(SAVED));
        }

        assertThat(countTransactions()).isZero();
    }

    @Test
    void aFailedSaveIsRepeatedBySePay() throws Exception {
        UUID order = placeOrder(null, courseId);
        String json = transfer(nextId(), codeOf(order), PRICE);
        execute("alter table payment_transaction add constraint blocked check (amount < 0) not valid");

        sendWebhook(json, KEY)
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(REFUSED));
        assertThat(countTransactions()).isZero();

        allowEverything();
        sendWebhook(json, KEY).andExpect(status().isOk());
        waitUntilEventsAreHandled();
        assertBought(order);
    }

    @ParameterizedTest
    @ValueSource(strings = {"id", "transferType", "transferAmount", "accountNumber", "transactionDate"})
    void aMissingFieldIsRefused(String field) throws Exception {
        String json = transfer(nextId(), "hello", PRICE).replace("\"" + field + "\"", "\"other\"");

        expectInvalid(sendWebhook(json, KEY));
    }

    @Test
    void anUnreadableBodyIsRefused() throws Exception {
        expectInvalid(sendWebhook("{broken", KEY));
        expectInvalid(sendWebhook("", KEY));
        expectInvalid(sendWebhook(transfer(nextId(), "hello", PRICE).replace("2027-01-10", "10/01/2027"), KEY));
        expectInvalid(mockMvc.perform(post(WEBHOOK)
                .contentType(MediaType.TEXT_PLAIN)
                .content("hello")
                .header(HttpHeaders.AUTHORIZATION, KEY)));
    }

    @Test
    void theAnswerIsTheSameInEveryLanguage(CapturedOutput output) throws Exception {
        for (String language : List.of("vi", "en", "fr")) {
            expectInvalid(mockMvc.perform(post(WEBHOOK)
                    .header(HttpHeaders.AUTHORIZATION, KEY)
                    .header(HttpHeaders.ACCEPT_LANGUAGE, language)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{}")));
        }
        assertThat(output).contains("Refused an invalid webhook from SePay: ").doesNotContain("không được để trống");
    }

    private void expectInvalid(ResultActions response) throws Exception {
        response.andExpect(status().isBadRequest()).andExpect(content().string(REFUSED));
        assertThat(countTransactions()).isZero();
    }

    // --- Order status

    @Test
    void theStudentCanAskForTheOrderStatus() throws Exception {
        UUID order = placeOrder(null, courseId);
        String code = codeOf(order);
        expectStatus(order, EOrderStatus.PENDING, null);

        receive(code, PRICE - 1);
        expectStatus(order, EOrderStatus.FAILURE, EFailureCode.UNDER_REVIEW);
        receive(code, PRICE);
        expectStatus(order, EOrderStatus.SUCCESS, null);

        expectError(orderStatus(order, enrolledStudent), "400", ErrorCode.ORDER_NOT_FOUND);
        expectError(orderStatus(UUID.randomUUID(), student), "400", ErrorCode.ORDER_NOT_FOUND);
        requestStatusAnonymously(order);
    }

    private void requestStatusAnonymously(UUID order) throws Exception {
        mockMvc.perform(get("/api/v1/orders/{id}/status", order))
                .andExpect(jsonPath("$.data").value(ErrorCode.UNAUTHENTICATED.getCode()));
    }

    @SafeVarargs
    private static List<ResultActions> sendAtOnce(Callable<ResultActions>... requests) throws Exception {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<ResultActions> responses = new ArrayList<>();
            for (Future<ResultActions> response : executor.invokeAll(List.of(requests))) {
                responses.add(response.get());
            }
            return responses;
        }
    }
}
