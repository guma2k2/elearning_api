package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.order.model.EOrderStatus;
import com.backend.elearning.payment.model.EPaymentStatus;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/** Who can still use a coupon, and which orders count as a use. */
class CouponUseTest extends PurchaseApiTest {

    private static final String CANCELLED = "24";

    // --- Total number of uses

    @Test
    void couponStopsWhenAllUsesAreTaken() throws Exception {
        createCoupon(code, 10, 2);
        Long course = courseId;
        UUID first = placeOrderAs(newStudent("a"), code, course);
        placeOrderAs(newStudent("b"), code, course);

        expectUsedUp(check());
        expectUsedUp(sendOrder(code, course));

        pay(first, CANCELLED);
        check().andExpect(jsonPath("$.status").value("200"));
        placeOrder(code, course);
        expectUsedUp(check());
    }

    @Test
    void maxUsesCanBeSetBelowTheNumberOfUses() throws Exception {
        Long coupon = createCoupon(code, 10, null);
        UUID order = placeOrderAs(newStudent("a"), code, courseId);
        placeOrderAs(newStudent("b"), code, courseId);

        sendJson(put(COUPONS + "/{id}", coupon), couponJson(code, 10, 1, NOW.minusDays(1), NOW.plusDays(1)))
                .andExpect(jsonPath("$.data.max_uses").value(1))
                .andExpect(jsonPath("$.data.used_count").value(2));

        expectUsedUp(sendOrder(code, courseId));
        assertUnpaid(order);
    }

    @RepeatedTest(3)
    void lastUseGoesToOneStudent() throws Exception {
        createCoupon(code, 10, 1);
        String a = newStudent("a");
        String b = newStudent("b");
        String c = newStudent("c");

        assertThat(errorsWhenSentAtOnce(
                        () -> sendOrderAs(a, code, courseId),
                        () -> sendOrderAs(b, code, courseId),
                        () -> sendOrderAs(c, code, courseId)))
                .containsExactlyInAnyOrder(
                        null, ErrorCode.COUPON_USED_UP.getCode(), ErrorCode.COUPON_USED_UP.getCode());
    }

    // --- One use for each student

    @Test
    void studentCannotUseACouponAgainAfterPaying() throws Exception {
        createCoupon(code, 10, 1);
        Long first = courseId;
        Long second = newCourse(300_000L);
        UUID paid = placeOrder(code, first);
        UUID unrelated = placeOrder(null, second);
        pay(paid, PAID);

        // Also without uses left, this is the more useful answer.
        expectError(sendOrder(code, second), "400", ErrorCode.COUPON_ALREADY_USED);

        assertUnpaid(unrelated);
        assertThat(orders(student)).hasSize(2);
    }

    @Test
    void paidOrderCountsBeforeItIsCompleted() throws Exception {
        createCoupon(code, 10, null);
        Long first = courseId;
        Long second = newCourse(300_000L);
        UUID paid = placeOrder(code, first);
        transaction.executeWithoutResult(_ -> payment(paid).setStatus(EPaymentStatus.COMPLETED));

        expectError(sendOrder(code, second), "400", ErrorCode.COUPON_ALREADY_USED);

        assertThat(order(paid).getStatus()).isEqualTo(EOrderStatus.PENDING);
        assertThat(payment(paid).getStatus()).isEqualTo(EPaymentStatus.COMPLETED);
    }

    @Test
    void refundedOrderStillCounts() throws Exception {
        createCoupon(code, 10, null);
        Long first = courseId;
        Long second = newCourse(300_000L);
        UUID order = placeOrder(code, first);
        pay(placeOrder(null, first), PAID);
        pay(order, PAID);
        assertThat(payment(order).getRefundAmount()).isEqualTo(180_000L);

        expectError(sendOrder(code, second), "400", ErrorCode.COUPON_ALREADY_USED);
    }

    @Test
    void failedPaymentReleasesTheCoupon() throws Exception {
        createCoupon(code, 10, 1);
        pay(placeOrder(code, courseId), CANCELLED);

        placeOrder(code, courseId);
    }

    // --- Replacing unpaid orders

    @Test
    void orderForTheSameCourseTakesOverTheUse() throws Exception {
        createCoupon(code, 10, 1);
        UUID old = placeOrder(code, courseId);

        UUID replacement = placeOrder(code, courseId);

        assertReplaced(old, replacement);
        assertUses(1);
    }

    @Test
    void orderForAnotherCourseTakesOverTheUse() throws Exception {
        createCoupon(code, 10, 1);
        Long first = courseId;
        Long second = newCourse(300_000L);
        UUID old = placeOrder(code, first);
        UUID withoutCoupon = placeOrder(null, newCourse(100_000L));

        UUID replacement = placeOrder(code, second);

        assertReplaced(old, replacement);
        assertUnpaid(withoutCoupon);
        assertUses(1);
    }

    @RepeatedTest(3)
    void twoOrdersAtOnceWithTheSameCouponLeaveOne() throws Exception {
        createCoupon(code, 10, 1);
        Long first = courseId;
        Long second = newCourse(300_000L);

        assertThat(errorsWhenSentAtOnce(() -> sendOrder(code, first), () -> sendOrder(code, second)))
                .containsOnlyNulls();

        assertThat(orders(student))
                .extracting(order -> order.getStatus())
                .containsExactly(EOrderStatus.FAILURE, EOrderStatus.PENDING);
        assertUses(1);
    }

    @Test
    void latePaymentOfAReplacedOrderCountsEvenBeyondTheLimit() throws Exception {
        createCoupon(code, 10, 1);
        Long first = courseId;
        Long second = newCourse(300_000L);
        UUID old = placeOrder(code, first);
        UUID replacement = placeOrder(code, second);

        pay(old, PAID);
        pay(replacement, PAID);

        assertThat(order(old).getStatus()).isEqualTo(EOrderStatus.SUCCESS);
        assertThat(payment(old).getAmount()).isEqualTo(180_000L);
        assertThat(order(replacement).getStatus()).isEqualTo(EOrderStatus.SUCCESS);
        assertUses(2);
    }

    // --- Coupons that save nothing, and refused orders

    @Test
    void couponIsNotUsedWhenTheOrderAlreadyCostsNothing() throws Exception {
        createCoupon(code, 10, 1);
        Long paidCourse = courseId;
        UUID held = placeOrder(code, paidCourse);
        Long free = newCourse(1L);
        updateCourse(course -> {
            course.setFree(true);
            course.setPrice(null);
        });

        UUID order = placeOrder(code, free);
        waitUntilEventsAreHandled();

        assertThat(order(order).getStatus()).isEqualTo(EOrderStatus.SUCCESS);
        String response = body(mockMvc.perform(get("/api/v1/orders/user").with(as(student, "STUDENT"))));
        assertThat(JsonPath.<List<String>>read(response, "$.data[?(@.id == '%s')].coupon".formatted(order)))
                .containsExactly("No coupon");
        assertUnpaid(held);
        assertUses(1);
    }

    @Test
    void expiredCouponIsRefusedEvenWhenTheOrderCostsNothing() throws Exception {
        createCoupon(code, 10, null);
        createPromotion(100, NOW, NOW.plusDays(9), courseId);
        setTime(NOW.plusDays(2));

        expectError(sendOrder(code, courseId), "400", ErrorCode.COUPON_EXPIRED);
    }

    @Test
    void orderRefusedForItsCouponChangesNothing() throws Exception {
        createCoupon(code, 10, 1);
        placeOrderAs(newStudent("a"), code, courseId);
        UUID unpaid = placeOrder(null, courseId);
        mockMvc.perform(post("/api/v1/carts/add-to-cart/course/{id}", courseId).with(as(student, "STUDENT")));

        expectUsedUp(sendOrder(code, courseId));

        assertUnpaid(unpaid);
        assertThat(orders(student)).hasSize(1);
        mockMvc.perform(get("/api/v1/carts").with(as(student, "STUDENT")))
                .andExpect(jsonPath("$.data.length()").value(1));
        assertUses(1);
    }

    @Test
    void codeOfAnOrderIgnoresCase() throws Exception {
        createCoupon(code, 10, null);

        assertThat(payment(placeOrder(code.toLowerCase(), courseId)).getAmount())
                .isEqualTo(180_000L);
    }

    private ResultActions check() throws Exception {
        return mockMvc.perform(get("/api/v1/coupons/code/{code}", code));
    }

    private void expectUsedUp(ResultActions result) throws Exception {
        expectError(result, "400", ErrorCode.COUPON_USED_UP);
        result.andExpect(jsonPath("$.message").value("Coupon " + code + " has no uses left"));
    }

    private void assertUses(int uses) throws Exception {
        String response = body(mockMvc.perform(get(COUPONS + "/paging").with(ADMIN)));
        assertThat(JsonPath.<List<Integer>>read(
                        response, "$.data.content[?(@.code == '%s')].used_count".formatted(code)))
                .containsExactly(uses);
    }

    private void assertReplaced(UUID old, UUID replacement) {
        assertThat(order(old).getStatus()).isEqualTo(EOrderStatus.FAILURE);
        assertThat(order(old).getReasonFailed()).isEqualTo("Replaced by order " + replacement);
        assertThat(payment(old).getStatus()).isEqualTo(EPaymentStatus.FAILED);
        assertUnpaid(replacement);
    }

    private void assertUnpaid(UUID order) {
        assertThat(order(order).getStatus()).isEqualTo(EOrderStatus.PENDING);
        assertThat(payment(order).getStatus()).isEqualTo(EPaymentStatus.PENDING);
    }

    private String newStudent(String prefix) {
        String email = prefix + "-" + student;
        transaction.executeWithoutResult(_ -> entityManager.persist(Student.builder()
                .email(email)
                .password("")
                .active(true)
                .emailVerified(true)
                .build()));
        return email;
    }
}
