package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.order.internal.PurchaseEventRetry;
import com.backend.elearning.order.model.EOrderStatus;
import com.backend.elearning.payment.model.EPaymentStatus;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

/** What an order costs, and what that means for refunds and revenue. */
class OrderPriceTest extends PurchaseApiTest {

    private static final String MY_ORDERS = "/api/v1/orders/user";

    @Autowired
    private PurchaseEventRetry purchaseEventRetry;

    // --- Calculation

    @Test
    void promotionThenCouponAsInTheExampleOfTheSpec() throws Exception {
        Long course1 = courseId;
        Long course2 = newCourse(300_000L);
        createRunningPromotion(30, course1);
        createCoupon(code, 10, null);

        UUID order = placeOrder(code, course1, course2);

        assertPrices(order, List.of(200_000, 300_000), List.of(126_000, 270_000), 396_000);
        assertThat(payment(order).getAmount()).isEqualTo(396_000L);
        assertThat(body(requestPaymentLink(order))).contains("vnp_Amount=39600000&");
    }

    @Test
    void everyDiscountIsRoundedDown() throws Exception {
        updateCourse(course -> course.setPrice(99_999L));
        createRunningPromotion(33, courseId);
        createCoupon(code, 7, null);

        assertPrices(placeOrder(code, courseId), List.of(99_999), List.of(62_310), 62_310);
    }

    @Test
    void laterChangesDoNotAffectTheOrder() throws Exception {
        Long promotion = createRunningPromotion(30, courseId);
        Long coupon = createCoupon(code, 10, null);
        UUID order = placeOrder(code, courseId);

        sendJson(put(COUPONS + "/{id}", coupon), couponJson(code, 90, null, NOW.minusDays(1), NOW.plusDays(1)));
        sendJson(put(PROMOTIONS + "/{id}", promotion), promotionJson("Sale", 80, NOW.minusDays(1), NOW.plusDays(1)));
        updateCourse(course -> course.setPrice(1_000L));

        assertPrices(order, List.of(200_000), List.of(126_000), 126_000);
        assertThat(payment(order).getAmount()).isEqualTo(126_000L);
    }

    @Test
    void everyOrderListShowsTheSamePrices() throws Exception {
        createCoupon(code, 10, null);
        UUID order = placeOrder(code, courseId);

        for (String response : List.of(
                body(mockMvc.perform(get(MY_ORDERS + "/status/PENDING").with(as(student, "STUDENT")))),
                body(mockMvc.perform(get("/api/v1/admin/orders/paging")
                                .param("pageSize", "1000")
                                .with(ADMIN)))
                        .replace("\"content\":", "\"list\":"))) {
            Map<String, Object> found = JsonPath.<List<Map<String, Object>>>read(
                            response, "$.data..[?(@.total_price && @.id == '%s')]".formatted(order))
                    .getFirst();
            assertThat(found).containsEntry("total_price", 180_000);
            assertThat(JsonPath.<Integer>read(found, "$.order_details[0].final_price"))
                    .isEqualTo(180_000);
        }
    }

    // --- Invalid orders

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{}",
                "{\"order_details\": null}",
                "{\"order_details\": []}",
                "{\"order_details\": [null]}",
                "{\"order_details\": [{}]}",
                "{\"order_details\": [{\"course_id\": null}]}"
            })
    void orderWithoutACourseIsRefused(String body) throws Exception {
        expectError(
                mockMvc.perform(post("/api/v1/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body)
                        .with(as(student, "STUDENT"))),
                "400",
                ErrorCode.BAD_REQUEST);

        assertThat(orders(student)).isEmpty();
    }

    // --- Orders of 0 dong

    @Test
    void completeCouponEnrollsWithoutPaying() throws Exception {
        createCoupon(code, 100, null);

        UUID order = placeOrder(code, courseId);
        waitUntilEventsAreHandled();

        assertCompletedWithoutPaying(order);
        assertThat(order(order).getCoupon()).isNotNull();
    }

    @Test
    void completePromotionAndFreeCourseEnrollWithoutPaying() throws Exception {
        Long onPromotion = courseId;
        Long free = newCourse(1L);
        updateCourse(course -> {
            course.setFree(true);
            course.setPrice(null);
        });
        createRunningPromotion(100, onPromotion);

        UUID order = placeOrder(null, onPromotion, free);
        waitUntilEventsAreHandled();

        assertCompletedWithoutPaying(order);
        assertThat(enrollments(student, onPromotion)).isEqualTo(1);
        assertThat(enrollments(student, free)).isEqualTo(1);
    }

    @Test
    void failedEnrollmentOfAZeroOrderIsRetried() throws Exception {
        createCoupon(code, 100, null);
        execute("alter table learning_course add constraint no_new_rows check (id < 0) not valid");
        UUID order;
        try {
            order = placeOrder(code, courseId);
            await().until(() -> failedEvents() == 1);
        } finally {
            execute("alter table learning_course drop constraint no_new_rows");
        }
        assertThat(enrollments(student, courseId)).isZero();

        purchaseEventRetry.retryFailedEvents();
        waitUntilEventsAreHandled();

        assertCompletedWithoutPaying(order);
    }

    // --- Refunds

    @Test
    void refundIsTheFinalPriceOfTheOwnedCourse() throws Exception {
        Long owned = courseId;
        Long other = newCourse(300_000L);
        createRunningPromotion(30, owned);
        createCoupon(code, 10, null);
        UUID mixedOrder = placeOrder(code, owned, other);
        pay(placeOrder(null, owned), PAID);

        pay(mixedOrder, PAID);

        assertThat(payment(mixedOrder).getRefundAmount()).isEqualTo(126_000L);
        assertThat(enrollments(student, other)).isEqualTo(1);
    }

    // --- Revenue

    @Test
    void revenueIsWhatStudentsPaidForSuccessfulOrders() throws Exception {
        String instructor = transaction.execute(
                _ -> entityManager.find(Course.class, courseId).getUser().getEmail());
        Long course = courseId;
        createRunningPromotion(30, course);
        createCoupon(code, 10, null);
        UUID paid = placeOrder(code, course);
        String second = enrolledStudentWithoutTheCourse();
        placeOrderAs(second, null, course);
        pay(paid, PAID);
        execute("update orders set created_at = '2027-01-10 12:00:00' where student_id in"
                + " (select id from student where email in ('%s', '%s'))".formatted(student, second));

        String year = body(mockMvc.perform(
                get("/api/v1/statistic/time").param("year", "2027").with(as(instructor, "INSTRUCTOR"))));
        String month = body(mockMvc.perform(get("/api/v1/statistic/time")
                .param("year", "2027")
                .param("month", "1")
                .with(as(instructor, "INSTRUCTOR"))));
        String byCourse = body(mockMvc.perform(get("/api/v1/statistic/course")
                .param("from", "2027-01-01 00:00:00")
                .param("to", "2027-02-01 00:00:00")
                .with(as(instructor, "INSTRUCTOR"))));

        // This API divides by 100, as documented.
        assertThat(JsonPath.<Integer>read(year, "$.data[0].total")).isEqualTo(1_260);
        assertThat(JsonPath.<Integer>read(month, "$.data[9].total")).isEqualTo(1_260);
        assertThat(JsonPath.<Integer>read(byCourse, "$.data[0].price")).isEqualTo(126_000);
        assertThat(JsonPath.<Integer>read(byCourse, "$.data[0].quantity")).isEqualTo(1);
    }

    private String enrolledStudentWithoutTheCourse() {
        execute("delete from learning_course where course_id = " + courseId);
        return enrolledStudent;
    }

    private void assertCompletedWithoutPaying(UUID order) throws Exception {
        assertThat(order(order).getStatus()).isEqualTo(EOrderStatus.SUCCESS);
        assertThat(payment(order).getStatus()).isEqualTo(EPaymentStatus.COMPLETED);
        assertThat(payment(order).getAmount()).isZero();
        assertThat(payment(order).getPayDate()).isEqualTo(NOW);
        assertThat(payment(order).getRefundAmount()).isNull();
        assertThat(enrollments(student, courseId)).isEqualTo(1);
        expectError(requestPaymentLink(order), "400", ErrorCode.PAYMENT_ALREADY_PROCESSED);
    }

    private void assertPrices(UUID order, List<Integer> prices, List<Integer> finalPrices, int total) throws Exception {
        String response = body(mockMvc.perform(get(MY_ORDERS).with(as(student, "STUDENT")))
                .andExpect(jsonPath("$.status").value("200")));
        String path = "$.data[?(@.id == '%s')]".formatted(order);
        assertThat(JsonPath.<List<Integer>>read(response, path + ".order_details[*].price"))
                .containsExactlyInAnyOrderElementsOf(prices);
        assertThat(JsonPath.<List<Integer>>read(response, path + ".order_details[*].final_price"))
                .containsExactlyInAnyOrderElementsOf(finalPrices);
        assertThat(JsonPath.<List<Integer>>read(response, path + ".total_price"))
                .containsExactly(total);
    }

    private long failedEvents() {
        return ((Number) entityManager
                        .createNativeQuery("select count(*) from event_publication where status = 'FAILED'")
                        .getSingleResult())
                .longValue();
    }

    private void execute(String sql) {
        transaction.executeWithoutResult(
                _ -> entityManager.createNativeQuery(sql).executeUpdate());
    }
}
