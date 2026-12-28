package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.order.model.Coupon;
import com.jayway.jsonpath.JsonPath;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Managing coupons as an admin, and the public check of a code. */
class CouponApiTest extends PurchaseApiTest {

    private static final String CHECK = "/api/v1/coupons/code/{code}";

    @Test
    void codeIgnoresCaseAndSpacesAround() throws Exception {
        sendJson(
                        post(COUPONS),
                        couponJson("  " + code.toLowerCase() + " ", 10, null, NOW.minusDays(1), NOW.plusDays(1)))
                .andExpect(jsonPath("$.data.code").value(code));

        for (String sent : List.of(code, code.toLowerCase(), "c" + code.substring(1))) {
            mockMvc.perform(get(CHECK, sent)).andExpect(jsonPath("$.data.code").value(code));
        }
        expectError(
                sendJson(post(COUPONS), couponJson(code, 10, null, NOW, NOW.plusDays(1))),
                "400",
                ErrorCode.COUPON_CODE_DUPLICATED);
    }

    @Test
    void renamedCouponCannotTakeAnotherCode() throws Exception {
        createCoupon(code, 10, null);
        Long other = createCoupon(code + "-2", 10, null);

        expectError(
                sendJson(put(COUPONS + "/{id}", other), couponJson(code.toLowerCase(), 10, null, NOW, NOW.plusDays(1))),
                "400",
                ErrorCode.COUPON_CODE_DUPLICATED);
        sendJson(put(COUPONS + "/{id}", other), couponJson(code + "-2", 20, 5, NOW, NOW.plusDays(1)))
                .andExpect(jsonPath("$.data.discount_percent").value(20))
                .andExpect(jsonPath("$.data.max_uses").value(5));
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "code | null",
                "code | \"\"",
                "code | \"  \"",
                "code | \"SALE 20\"",
                "code | \"GIẢM20\"",
                "code | \"SALE/20\"",
                "code | \"A12345678901234567890123456789012345678901234567890\"",
                "discount_percent | null",
                "discount_percent | 0",
                "discount_percent | -50",
                "discount_percent | 101",
                "discount_percent | 10.5",
                "discount_percent | \"abc\"",
                "max_uses | 0",
                "max_uses | -1",
                "max_uses | 1.5",
                "start_time | null",
                "start_time | \"\"",
                "start_time | \"2027-01-01\"",
                "start_time | \"2027-02-31T00:00:00\"",
                "start_time | \"2027-01-01 00:00:00\"",
                "start_time | \"2027-01-01T00:00:00Z\"",
                "start_time | \"2027-01-01T00:00:00+07:00\"",
                "start_time | \"2027-01-01T00:00:00.5\"",
                "end_time | null",
                "end_time | \"01/02/2027 00:00:00\""
            })
    void invalidDataIsRefusedAndNothingIsSaved(String field, String value) throws Exception {
        Long coupon = createCoupon(code, 10, null);
        long saved = count();
        String body = jsonWith(field, value);

        expectError(sendJson(post(COUPONS), body), "400", ErrorCode.BAD_REQUEST);
        expectError(sendJson(put(COUPONS + "/{id}", coupon), body), "400", ErrorCode.BAD_REQUEST);

        assertThat(count()).isEqualTo(saved);
        assertThat(entityManager.find(Coupon.class, coupon).getDiscountPercent())
                .isEqualTo(10);
    }

    @Test
    void longestCodeAndLimitsAreAccepted() throws Exception {
        String longest = (code + "_").repeat(5).substring(0, 50);
        for (int percent : List.of(1, 100)) {
            id(sendJson(
                    post(COUPONS),
                    couponJson(longest.substring(0, 50 - percent % 2), percent, 1, NOW, NOW.plusSeconds(1))));
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void endMustBeAfterTheStart(int days) throws Exception {
        Long coupon = createCoupon(code, 10, null);
        String body = couponJson(code + "-X", 10, null, NOW, NOW.plusDays(days));

        expectError(sendJson(post(COUPONS), body), "400", ErrorCode.COUPON_INVALID_DATE_RANGE);
        expectError(sendJson(put(COUPONS + "/{id}", coupon), body), "400", ErrorCode.COUPON_INVALID_DATE_RANGE);

        assertThat(entityManager.find(Coupon.class, coupon).getCode()).isEqualTo(code);
    }

    @Test
    void couponRunsFromTheStartUntilJustBeforeTheEnd() throws Exception {
        sendJson(post(COUPONS), couponJson(code, 10, null, NOW, NOW.plusHours(1)));

        mockMvc.perform(get(CHECK, code)).andExpect(jsonPath("$.status").value("200"));
        setTime(NOW.plusHours(1).minusNanos(1000));
        mockMvc.perform(get(CHECK, code)).andExpect(jsonPath("$.status").value("200"));
        setTime(NOW.plusHours(1));
        expectError(mockMvc.perform(get(CHECK, code)), "400", ErrorCode.COUPON_EXPIRED);
        setTime(NOW.minusNanos(1000));
        expectError(mockMvc.perform(get(CHECK, code)), "400", ErrorCode.COUPON_EXPIRED);
    }

    @Test
    void onlyAdminsSeeTheNumberOfUses() throws Exception {
        Long older = createCoupon(code, 10, 3);
        Long newer = createCoupon(code + "-2", 10, null);
        placeOrder(code, courseId);

        Map<String, Object> publicCoupon = JsonPath.read(body(mockMvc.perform(get(CHECK, code))), "$.data");
        assertThat(publicCoupon).containsOnlyKeys("id", "discount_percent", "code", "start_time", "end_time");
        mockMvc.perform(get(COUPONS + "/paging").with(ADMIN))
                .andExpect(jsonPath("$.data.content[0].id").value(newer))
                .andExpect(jsonPath("$.data.content[0].max_uses").isEmpty())
                .andExpect(jsonPath("$.data.content[0].used_count").value(0))
                .andExpect(jsonPath("$.data.content[1].id").value(older))
                .andExpect(jsonPath("$.data.content[1].max_uses").value(3))
                .andExpect(jsonPath("$.data.content[1].used_count").value(1));
        sendJson(put(COUPONS + "/{id}", older), couponJson(code, 10, 4, NOW, NOW.plusDays(1)))
                .andExpect(jsonPath("$.data.used_count").value(1));
    }

    @Test
    void onlyAdminsManageCoupons() throws Exception {
        Long coupon = createCoupon(code, 10, null);
        for (MockHttpServletRequestBuilder request : List.of(
                get(COUPONS + "/paging"),
                post(COUPONS),
                put(COUPONS + "/{id}", coupon),
                delete(COUPONS + "/{id}", coupon))) {
            for (String role : List.of("STUDENT", "INSTRUCTOR")) {
                expectError(mockMvc.perform(request.with(as(owner, role))), "403", ErrorCode.UNAUTHORIZED);
            }
        }
        for (HttpMethod method : List.of(HttpMethod.PUT, HttpMethod.DELETE)) {
            expectError(
                    mockMvc.perform(MockMvcRequestBuilders.request(method, COUPONS + "/{id}", coupon)),
                    "401",
                    ErrorCode.UNAUTHENTICATED);
        }
    }

    @Test
    void onlyAnUnusedCouponCanBeDeleted() throws Exception {
        Long used = createCoupon(code, 10, null);
        Long unused = createCoupon(code + "-2", 10, null);
        UUID order = placeOrder(code, courseId);

        expectError(remove(used), "400", ErrorCode.COUPON_HAS_ORDERS);
        remove(unused).andExpect(jsonPath("$.status").value("204"));

        assertThat(order(order).getCoupon().getId()).isEqualTo(used);
        assertThat(entityManager.find(Coupon.class, unused)).isNull();
        expectError(remove(unused), "400", ErrorCode.COUPON_NOT_FOUND);
    }

    @RepeatedTest(3)
    void sameCodeCreatedAtOnceIsSavedOnce() throws Exception {
        String body = couponJson(code, 10, null, NOW, NOW.plusDays(1));

        assertThat(errorsWhenSentAtOnce(() -> sendJson(post(COUPONS), body), () -> sendJson(post(COUPONS), body)))
                .containsExactlyInAnyOrder(null, ErrorCode.COUPON_CODE_DUPLICATED.getCode());
    }

    @RepeatedTest(5)
    void couponDeletedWhileAStudentOrders() throws Exception {
        Long coupon = createCoupon(code, 10, null);

        List<String> errors = errorsWhenSentAtOnce(() -> remove(coupon), () -> sendOrder(code, courseId));

        assertThat(errors)
                .isIn(
                        Arrays.asList(null, ErrorCode.COUPON_NOT_FOUND.getCode()),
                        Arrays.asList(ErrorCode.COUPON_HAS_ORDERS.getCode(), null));
    }

    private ResultActions remove(Long coupon) throws Exception {
        return mockMvc.perform(delete(COUPONS + "/{id}", coupon).with(ADMIN));
    }

    private String jsonWith(String field, String value) {
        String valid = couponJson(code + "-X", 20, 5, NOW, NOW.plusDays(1));
        return valid.replaceFirst("(\"" + field + "\": )(\"[^\"]*\"|\\d+)", "$1" + value);
    }

    private long count() {
        return entityManager
                .createQuery("select count(c) from Coupon c", Long.class)
                .getSingleResult();
    }
}
