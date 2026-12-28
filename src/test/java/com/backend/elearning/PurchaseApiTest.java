package com.backend.elearning;

import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.util.UtcClock;
import com.backend.elearning.order.model.Order;
import com.backend.elearning.payment.internal.VNPayUtils;
import com.backend.elearning.payment.model.Payment;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.modulith.events.core.EventPublicationRegistry;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Shared steps for buying courses with coupons and promotions, at a time that the test can set. */
abstract class PurchaseApiTest extends CourseApiTest {

    protected static final String COUPONS = "/api/v1/admin/coupons";
    protected static final String PROMOTIONS = "/api/v1/admin/promotions";
    protected static final String IPN = "/api/v1/payments/vn-pay-ipn";
    protected static final String PAID = "00";
    protected static final String BANK_TRAN_NO = "VNP14514775";
    protected static final RequestPostProcessor ADMIN = as("admin", "ADMIN");
    protected static final LocalDateTime NOW = LocalDateTime.of(2027, 1, 10, 12, 0);

    private static final DateTimeFormatter REQUEST_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    @MockitoSpyBean
    protected UtcClock clock;

    @Autowired
    private EventPublicationRegistry eventPublications;

    protected String student;
    /** Unique for each test, in upper case. */
    protected String code;

    @BeforeEach
    void startAtAFixedTime() {
        student = otherStudent;
        code = "C-" + slug.substring(slug.indexOf('-') + 1).toUpperCase();
        setTime(NOW);
    }

    /** In UTC, which is also the time zone of an account without one. */
    protected void setTime(LocalDateTime time) {
        doReturn(utc(time)).when(clock).now();
    }

    /** Creates a second course. The student stays the same. */
    protected Long newCourse(long price) {
        createCourse();
        updateCourse(course -> course.setPrice(price));
        return courseId;
    }

    // --- Coupons and promotions

    protected Long createCoupon(String code, int percent, Integer maxUses) throws Exception {
        return id(sendJson(post(COUPONS), couponJson(code, percent, maxUses, NOW.minusDays(1), NOW.plusDays(1))));
    }

    protected static String couponJson(
            String code, int percent, Integer maxUses, LocalDateTime start, LocalDateTime end) {
        return """
                {"code": "%s", "discount_percent": %d, "max_uses": %s, "start_time": "%s", "end_time": "%s"}
                """.formatted(code, percent, maxUses, start.format(REQUEST_TIME), end.format(REQUEST_TIME));
    }

    protected Long createPromotion(int percent, LocalDateTime start, LocalDateTime end, Long... courses)
            throws Exception {
        Long promotion = id(sendJson(post(PROMOTIONS), promotionJson("Sale", percent, start, end)));
        for (Long course : courses) {
            addToPromotion(course, promotion).andExpect(jsonPath("$.status").value("204"));
        }
        return promotion;
    }

    protected Long createRunningPromotion(int percent, Long... courses) throws Exception {
        return createPromotion(percent, NOW.minusDays(1), NOW.plusDays(1), courses);
    }

    protected static String promotionJson(String name, int percent, LocalDateTime start, LocalDateTime end) {
        return """
                {"name": "%s", "discount_percent": %d, "start_time": "%s", "end_time": "%s"}
                """.formatted(name, percent, start.format(REQUEST_TIME), end.format(REQUEST_TIME));
    }

    protected ResultActions addToPromotion(Long course, Long promotion) throws Exception {
        return mockMvc.perform(post("/api/v1/admin/add/course/{course}/to/promotion/{promotion}", course, promotion)
                .with(ADMIN));
    }

    /** Sends the request as an admin. */
    protected ResultActions sendJson(MockHttpServletRequestBuilder request, String json) throws Exception {
        return mockMvc.perform(
                request.contentType(MediaType.APPLICATION_JSON).content(json).with(ADMIN));
    }

    // --- Orders and payments

    protected UUID placeOrder(String coupon, Long... courses) throws Exception {
        return placeOrderAs(student, coupon, courses);
    }

    protected UUID placeOrderAs(String buyer, String coupon, Long... courses) throws Exception {
        return UUID.fromString(JsonPath.read(
                body(sendOrderAs(buyer, coupon, courses)
                        .andExpect(jsonPath("$.status").value("200"))),
                "$.data"));
    }

    protected ResultActions sendOrder(String coupon, Long... courses) throws Exception {
        return sendOrderAs(student, coupon, courses);
    }

    protected ResultActions sendOrderAs(String buyer, String coupon, Long... courses) throws Exception {
        String details =
                Arrays.stream(courses).map("{\"course_id\": %d}"::formatted).collect(Collectors.joining(", "));
        String couponJson = coupon == null ? "null" : "\"" + coupon + "\"";
        return mockMvc.perform(post("/api/v1/orders")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"coupon_code\": %s, \"order_details\": [%s]}".formatted(couponJson, details))
                .with(as(buyer, "STUDENT")));
    }

    protected ResultActions requestPaymentLink(UUID order) throws Exception {
        return mockMvc.perform(post("/api/v1/payments/vn-pay")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"order_id\": \"%s\"}".formatted(order))
                .with(as(ownerOf(order), "STUDENT")));
    }

    protected void pay(UUID order, String resultCode) throws Exception {
        notifyPayment(order, resultCode);
        waitUntilEventsAreHandled();
    }

    /** What VNPay's servers send after a payment. */
    protected String notifyPayment(UUID order, String resultCode) throws Exception {
        return body(mockMvc.perform(paymentResult(IPN, order, resultCode, resultCode)));
    }

    /** A signed result, as VNPay sends it to its IPN address and with the student who returns to the website. */
    protected MockHttpServletRequestBuilder paymentResult(
            String url, UUID order, String responseCode, String transactionStatus) {
        Payment payment = payment(order);
        Map<String, String> params = new HashMap<>(Map.of(
                "vnp_TmnCode",
                "TESTTMN",
                "vnp_TxnRef",
                payment.getTxnRef(),
                "vnp_Amount",
                String.valueOf(payment.getAmount() * 100),
                "vnp_PayDate",
                "20270110121000",
                "vnp_BankTranNo",
                BANK_TRAN_NO,
                "vnp_ResponseCode",
                responseCode,
                "vnp_TransactionStatus",
                transactionStatus));
        params.put("vnp_TransactionNo", payment.getTxnRef().substring(0, 15));
        params.put("vnp_SecureHash", VNPayUtils.hmacSHA512("test-secret", VNPayUtils.getPaymentURL(params, false)));
        MockHttpServletRequestBuilder request = get(url);
        params.forEach(request::param);
        return request;
    }

    /** Events are stored in the same transaction as the change, so none can be missed here. */
    protected void waitUntilEventsAreHandled() {
        await().until(() -> eventPublications.findIncompletePublications().isEmpty());
    }

    protected Order order(UUID orderId) {
        return entityManager.find(Order.class, orderId);
    }

    protected String ownerOf(UUID orderId) {
        return entityManager
                .createQuery("select o.student.email from Order o where o.id = :id", String.class)
                .setParameter("id", orderId)
                .getSingleResult();
    }

    protected Payment payment(UUID orderId) {
        return entityManager
                .createQuery("select p from Payment p where p.orderId = :orderId", Payment.class)
                .setParameter("orderId", orderId)
                .getSingleResult();
    }

    protected List<Order> orders(String buyer) {
        return entityManager
                .createQuery("select o from Order o where o.student.email = :email order by o.id", Order.class)
                .setParameter("email", buyer)
                .getResultList();
    }

    protected long enrollments(String buyer, Long course) {
        return entityManager
                .createQuery(
                        "select count(lc) from LearningCourse lc where lc.student.email = :email and lc.course.id = :course",
                        Long.class)
                .setParameter("email", buyer)
                .setParameter("course", course)
                .getSingleResult();
    }

    // --- Responses

    protected static Long id(ResultActions result) throws Exception {
        return JsonPath.<Number>read(body(result.andExpect(jsonPath("$.status").value("200"))), "$.data.id")
                .longValue();
    }

    protected static String body(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }

    /** The error code, or null when the request succeeded. */
    protected static String errorCode(ResultActions result) throws Exception {
        String body = body(result);
        return "400".equals(JsonPath.read(body, "$.status")) ? JsonPath.read(body, "$.data") : null;
    }

    @SafeVarargs
    protected static List<String> errorsWhenSentAtOnce(Callable<ResultActions>... requests) throws Exception {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<String> errors = new ArrayList<>();
            for (Future<ResultActions> response : executor.invokeAll(Arrays.asList(requests))) {
                errors.add(errorCode(response.get()));
            }
            return errors;
        }
    }
}
