package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.User;
import com.jayway.jsonpath.JsonPath;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** The times that admins enter for coupons and promotions (spec 017, rules 6 to 9). */
class LocalTimeInputTest extends PurchaseApiTest {

    private static final String FEBRUARY = "2027-02-01T00:00:00";
    private static final String FEBRUARY_IN_VIETNAM = "2027-01-31T17:00:00Z";

    private String admin;

    @BeforeEach
    void createAdmin() {
        admin = "admin-" + slug + "@example.com";
        transaction.executeWithoutResult(_ -> entityManager.persist(User.builder()
                .email(admin)
                .firstName("Ad")
                .lastName("Min")
                .active(true)
                .role(ERole.ROLE_ADMIN)
                .build()));
    }

    @ParameterizedTest
    @CsvSource({
        ", , 2027-02-01T00:00:00Z",
        "Asia/Ho_Chi_Minh, , 2027-01-31T17:00:00Z",
        ", Asia/Ho_Chi_Minh, 2027-01-31T17:00:00Z",
        "America/New_York, Asia/Ho_Chi_Minh, 2027-01-31T17:00:00Z",
        "Asia/Ho_Chi_Minh, UTC, 2027-02-01T00:00:00Z",
        ", Asia/Saigon, 2027-01-31T17:00:00Z"
    })
    void theTimeZoneOfTheRequestWinsOverTheAccount(String ofAccount, String ofRequest, String expected)
            throws Exception {
        setTimeZone(ofAccount);

        for (String path : new String[] {COUPONS, PROMOTIONS}) {
            create(path, FEBRUARY, ofRequest)
                    .andExpect(jsonPath("$.status").value("200"))
                    .andExpect(jsonPath("$.data.start_time").value(expected));
        }
    }

    @ParameterizedTest
    @CsvSource({
        "2027-02-01T00:00, Asia/Ho_Chi_Minh, 2027-01-31T17:00:00Z",
        // Skipped, and happens twice, when clocks change.
        "2027-03-14T02:30:00, America/New_York, 2027-03-14T07:30:00Z",
        "2027-11-07T01:30:00, America/New_York, 2027-11-07T05:30:00Z"
    })
    void theLocalTimeIsConverted(String start, String timezone, String expected) throws Exception {
        for (String path : new String[] {COUPONS, PROMOTIONS}) {
            create(path, start, timezone)
                    .andExpect(jsonPath("$.data.start_time").value(expected));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"+07:00", "GMT+7", "SystemV/PST8", "abc", ""})
    void unknownTimeZonesSaveNothing(String timezone) throws Exception {
        for (String path : new String[] {COUPONS, PROMOTIONS}) {
            long saved = count(path);

            expectError(create(path, FEBRUARY, timezone), "400", ErrorCode.BAD_REQUEST);

            assertThat(count(path)).isEqualTo(saved);
        }
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "2027-01-10T12:00:00Z",
                "2027-01-10T12:00:00+07:00",
                "2027-02-31T00:00:00",
                "2027-01-10 12:00:00",
                "2027-01-10T12:00:00.5",
                "1799550000"
            })
    void otherFormatsSaveNothing(String start) throws Exception {
        for (String path : new String[] {COUPONS, PROMOTIONS}) {
            long saved = count(path);

            expectError(create(path, start, null), "400", ErrorCode.BAD_REQUEST);

            assertThat(count(path)).isEqualTo(saved);
        }
    }

    @Test
    void theNewTimeZoneOfAnAccountDoesNotMoveASavedCoupon() throws Exception {
        setTimeZone("Asia/Ho_Chi_Minh");
        create(COUPONS, FEBRUARY, null);

        setTimeZone("America/New_York");

        setTime(NOW.withMonth(3));
        mockMvc.perform(get("/api/v1/coupons/code/{code}", code))
                .andExpect(jsonPath("$.data.start_time").value(FEBRUARY_IN_VIETNAM));
    }

    @Test
    void anUpdateAlsoUsesTheTimeZone() throws Exception {
        Integer coupon = JsonPath.read(content(create(COUPONS, FEBRUARY, null)), "$.data.id");

        mockMvc.perform(put(COUPONS + "/{id}", coupon)
                        .with(as(admin, "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(COUPONS, FEBRUARY, "Asia/Ho_Chi_Minh")))
                .andExpect(jsonPath("$.data.start_time").value(FEBRUARY_IN_VIETNAM));
    }

    private void setTimeZone(@Nullable String timezone) {
        transaction.executeWithoutResult(
                _ -> entityManager.merge(findStaff(admin)).setTimezone(timezone));
    }

    private ResultActions create(String path, String start, @Nullable String timezone) throws Exception {
        return mockMvc.perform(post(path)
                .with(as(admin, "ADMIN"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(path, start, timezone)));
    }

    /** Only the fields that the request has, so coupons and promotions get their own. */
    private String body(String path, String start, @Nullable String timezone) {
        String name = path.equals(COUPONS) ? "\"code\": \"%s\"".formatted(code) : "\"name\": \"Sale\"";
        String zone = timezone == null ? "" : ", \"timezone\": \"%s\"".formatted(timezone);
        return "{%s, \"discount_percent\": 10, \"start_time\": \"%s\", \"end_time\": \"2027-12-01T00:00:00\"%s}"
                .formatted(name, start, zone);
    }

    private long count(String path) {
        String entity = path.equals(COUPONS) ? "Coupon" : "Promotion";
        return entityManager
                .createQuery("select count(e) from " + entity + " e", Long.class)
                .getSingleResult();
    }

    private static String content(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }
}
