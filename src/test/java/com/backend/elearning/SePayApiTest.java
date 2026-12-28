package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.User;
import com.backend.elearning.order.api.DailyRevenueDto;
import com.backend.elearning.order.model.EFailureCode;
import com.backend.elearning.order.model.EOrderStatus;
import com.backend.elearning.order.service.OrderDetailService;
import com.backend.elearning.payment.model.PaymentTransaction;
import com.backend.elearning.payment.service.PaymentService;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Shared steps for paying with a bank transfer. */
abstract class SePayApiTest extends PurchaseApiTest {

    protected static final String WEBHOOK = "/api/v1/payments/sepay-webhook";
    protected static final String TRANSACTIONS = "/api/v1/admin/payments/transactions";
    protected static final String KEY = "Apikey test-sepay-key";
    protected static final long PRICE = 200_000L;
    protected static final String NO_CODE = "NO_CODE";
    protected static final String ALREADY_PAID = "ALREADY_PAID";
    protected static final String SAVED = "{\"success\":true}";

    private static final AtomicLong IDS = new AtomicLong(92_704);

    @Autowired
    protected PaymentService paymentService;

    @Autowired
    private OrderDetailService orderDetailService;

    protected Long adminId;
    protected RequestPostProcessor admin;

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
        execute("delete from payment_transaction");
        // A review of a transfer cannot be listed without the transfer.
        execute("update payment set review_reason = null where result_at is null");
        // Every active admin is notified about money, so admins left by earlier tests would make each payment slower.
        execute("update \"user\" set active = false where role = 'ROLE_ADMIN'");
    }

    protected void allowEverything() {
        execute("alter table payment_transaction drop constraint if exists blocked");
    }

    protected void execute(String sql) {
        transaction.executeWithoutResult(
                _ -> entityManager.createNativeQuery(sql).executeUpdate());
    }

    // --- Requests

    protected ResultActions requestQr(UUID order) throws Exception {
        return mockMvc.perform(post("/api/v1/payments/sepay")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"order_id\": \"%s\"}".formatted(order))
                .with(as(ownerOf(order), "STUDENT")));
    }

    protected String codeOf(UUID order) throws Exception {
        return JsonPath.read(body(requestQr(order)), "$.data.content");
    }

    protected static long nextId() {
        return IDS.incrementAndGet();
    }

    protected static String transfer(long id, String content, long amount) {
        return """
                {"id": %d, "gateway": "TPBank", "transactionDate": "2027-01-10 12:05:37",
                 "accountNumber": "0123499999", "code": null, "content": "%s", "transferType": "in",
                 "transferAmount": %d, "accumulated": 19077000, "subAccount": null,
                 "referenceCode": "FT%d", "description": ""}
                """.formatted(id, content, amount, id);
    }

    protected ResultActions sendWebhook(String json, String authorization) throws Exception {
        var request = post(WEBHOOK).contentType(MediaType.APPLICATION_JSON).content(json);
        if (authorization != null) {
            request.header(HttpHeaders.AUTHORIZATION, authorization);
        }
        return mockMvc.perform(request);
    }

    /** Sends a new transfer without waiting until it is handled. */
    protected long notifyTransfer(String content, long amount) throws Exception {
        long id = nextId();
        sendWebhook(transfer(id, content, amount), KEY)
                .andExpect(status().isOk())
                .andExpect(content().string(SAVED));
        return id;
    }

    protected PaymentTransaction receive(String content, long amount) throws Exception {
        long id = notifyTransfer(content, amount);
        waitUntilEventsAreHandled();
        return transactionOf(id);
    }

    protected ResultActions decideTransaction(Long id, String json) throws Exception {
        return mockMvc.perform(put(TRANSACTIONS + "/{id}", id)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .with(admin));
    }

    protected ResultActions assign(Long id, UUID order) throws Exception {
        return decideTransaction(id, "{\"decision\": \"ASSIGN\", \"order_id\": \"%s\"}".formatted(order));
    }

    protected ResultActions close(Long id) throws Exception {
        return decideTransaction(id, "{\"decision\": \"CLOSE\"}");
    }

    protected ResultActions review(UUID order, String decision) throws Exception {
        ResultActions result = mockMvc.perform(
                put("/api/v1/admin/payments/{id}/review", payment(order).getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\": \"%s\"}".formatted(decision))
                        .with(admin));
        waitUntilEventsAreHandled();
        return result;
    }

    // --- What is true now

    protected PaymentTransaction transactionOf(long providerId) {
        return entityManager
                .createQuery(
                        "select t from PaymentTransaction t left join fetch t.payment where t.providerTransactionId = :id",
                        PaymentTransaction.class)
                .setParameter("id", String.valueOf(providerId))
                .getSingleResult();
    }

    protected long countTransactions() {
        return entityManager
                .createQuery("select count(t) from PaymentTransaction t", Long.class)
                .getSingleResult();
    }

    protected List<Map<String, Object>> waitingTransactions() throws Exception {
        return adminList("transactions");
    }

    protected List<Map<String, Object>> adminList(String name) throws Exception {
        String response = body(mockMvc.perform(
                get("/api/v1/admin/payments/" + name).param("pageSize", "1000").with(admin)));
        return JsonPath.read(response, "$.data.content[*]");
    }

    protected Map<String, Object> onlyRowOf(String list, UUID order) throws Exception {
        List<Map<String, Object>> rows = adminList(list).stream()
                .filter(row -> order.toString().equals(row.get("order_id")))
                .toList();
        assertThat(rows).hasSize(1);
        return rows.getFirst();
    }

    protected long revenue() {
        LocalDate start = NOW.toLocalDate().withDayOfYear(1);
        return orderDetailService.findDailyRevenue(start, start.plusYears(1), ZoneOffset.UTC, null).stream()
                .mapToLong(DailyRevenueDto::total)
                .sum();
    }

    protected void assertBought(UUID order) {
        assertThat(order(order).getStatus()).isEqualTo(EOrderStatus.SUCCESS);
        assertThat(order(order).getFailureCode()).isNull();
        assertThat(enrollments(student, courseId)).isEqualTo(1);
    }

    protected void assertUnderReview(UUID order, long receivedAmount) throws Exception {
        assertThat(order(order).getStatus()).isEqualTo(EOrderStatus.FAILURE);
        assertThat(order(order).getFailureCode()).isEqualTo(EFailureCode.UNDER_REVIEW);
        assertThat(enrollments(student, courseId)).isZero();
        assertThat(onlyRowOf("reviews", order))
                .containsEntry("method", "SEPAY")
                .containsEntry("reason", "AMOUNT_MISMATCH")
                .containsEntry("received_amount", (int) receivedAmount);
    }

    protected void waitForFailedEvent() {
        await().until(() -> ((Number) entityManager
                                .createNativeQuery("select count(*) from event_publication where status = 'FAILED'")
                                .getSingleResult())
                        .intValue()
                == 1);
    }

    protected ResultActions orderStatus(UUID order, String caller) throws Exception {
        return mockMvc.perform(get("/api/v1/orders/{id}/status", order).with(as(caller, "STUDENT")));
    }

    protected void expectStatus(UUID order, EOrderStatus expected, EFailureCode failureCode) throws Exception {
        orderStatus(order, ownerOf(order))
                .andExpect(jsonPath("$.data.status").value(expected.name()))
                .andExpect(jsonPath("$.data.failure_code").value(failureCode == null ? null : failureCode.name()));
    }
}
