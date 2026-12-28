package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** The statistics, payouts and order list in the time zone of an account (spec 017, rules 6, 7 and 9 to 12). */
class TimeZoneReportTest extends StatisticApiTest {

    private static final String VIETNAM = "Asia/Ho_Chi_Minh";
    private static final String NEW_YORK = "America/New_York";
    private static final String NUMBER = "0123499999";
    private static final String JANUARY = "2027-01";
    private static final String FEBRUARY = "2027-02";
    private static final String ORDERS = "/api/v1/admin/orders/paging";
    /** February in Vietnam, but January in UTC and in New York. */
    private static final LocalDateTime VIETNAM_FEBRUARY = LocalDateTime.of(2027, 1, 31, 17, 0);

    private static final LocalDateTime JANUARY_CAN_BE_PAID = LocalDateTime.of(2027, 2, 1, 12, 0);
    private static final LocalDateTime IN_MARCH = LocalDateTime.of(2027, 3, 10, 12, 0);

    // --- Statistics

    @Test
    void aSaleIsOnTheDayOfTheCaller() throws Exception {
        sellAt(LocalDateTime.of(2027, 1, 31, 23, 0));

        for (RequestPostProcessor caller : List.of(admin, instructor(owner))) {
            assertThat(totals(YEAR, caller)).startsWith(200_000, 0);
            assertThat(totals(YEAR + "&month=1", caller)).endsWith(200_000);
        }
        setTimeZone(owner, VIETNAM);
        setTimeZone(adminEmail(), VIETNAM);
        for (RequestPostProcessor caller : List.of(admin, instructor(owner))) {
            assertThat(totals(YEAR, caller)).startsWith(0, 200_000, 0);
            assertThat(totals(YEAR + "&month=2", caller)).startsWith(200_000, 0);
            assertThat(rows(TIME + EXPORT + YEAR + "&month=2", caller).get(1)).endsWith(200_000);
        }
    }

    @Test
    void thePeriodOfTheRevenuePerCourseIsInTheTimeZoneOfTheCaller() throws Exception {
        sellAt(VIETNAM_FEBRUARY);
        String february = "?from=2027-02-01T00:00&to=2027-02-28T23:59:59";
        String january = "?from=2027-01-01T00:00&to=2027-01-31T23:59:59";

        assertThat(courses(february, admin)).isEmpty();
        assertThat(courses(january, admin)).hasSize(1);
        setTimeZone(adminEmail(), VIETNAM);

        assertThat(courses(february, admin)).hasSize(1);
        assertThat(courses(january, admin)).isEmpty();
        assertThat(rows(COURSE + EXPORT + february, admin)).hasSize(2);
    }

    /** The day has 23 hours on 14 March and 25 hours on 7 November. */
    @ParameterizedTest
    @CsvSource({
        "3, 13, 2027-03-14T04:59:59.999999, 2027-03-14T05:00, 2027-03-15T03:59:59.999999, 2027-03-15T04:00",
        "11, 6, 2027-11-07T03:59:59.999999, 2027-11-07T04:00, 2027-11-08T04:59:59.999999, 2027-11-08T05:00"
    })
    void noSaleIsLostOrCountedTwiceWhenClocksChange(
            int month,
            int dayBefore,
            LocalDateTime before,
            LocalDateTime first,
            LocalDateTime last,
            LocalDateTime after)
            throws Exception {
        setTimeZone(adminEmail(), NEW_YORK);
        // Between them is the hour that is skipped, or that happens twice.
        for (LocalDateTime time : List.of(before, first, first.plusHours(2), first.plusHours(3), last, after)) {
            newCourse(100_000);
            sellAt(time);
        }

        List<Integer> days = totals(YEAR + "&month=" + month, admin);

        assertThat(days.subList(dayBefore - 1, dayBefore + 2)).containsExactly(100_000, 400_000, 100_000);
        assertThat(sum(days)).isEqualTo(600_000);
        assertThat(totals(YEAR, admin).get(month - 1)).isEqualTo(600_000);
    }

    @ParameterizedTest
    @ValueSource(strings = {VIETNAM, NEW_YORK, "Pacific/Kiritimati", "Etc/GMT+12"})
    void theFirstAndTheLastYearCanBeAskedForInEveryTimeZone(String timezone) throws Exception {
        setTimeZone(adminEmail(), timezone);

        for (String year : List.of("1", "9999")) {
            assertThat(totals("?year=" + year, admin)).hasSize(12).containsOnly(0);
        }
    }

    // --- Payouts

    @Test
    void theStatisticsAndThePayoutOfAnInstructorCountTheSameSales() throws Exception {
        String inVietnam = owner;
        Long first = courseId;
        String inNewYork = otherInstructor;
        Long second = newCourseOf(inNewYork, 300_000);
        setTimeZone(inVietnam, VIETNAM);
        setTimeZone(inNewYork, NEW_YORK);
        setTime(VIETNAM_FEBRUARY);
        pay(placeOrder(null, first, second), PAID);

        assertThat(totals(YEAR, instructor(inVietnam))).startsWith(0, 200_000, 0);
        assertThat(totals(YEAR, instructor(inNewYork))).startsWith(300_000, 0);
        setTime(JANUARY_CAN_BE_PAID);
        assertThat(payable(inVietnam)).isZero();
        assertThat(payable(inNewYork)).isEqualTo(150_000);
        assertThat(due(JANUARY)).containsExactly(Map.entry(inNewYork, 150_000));
        saveAccount(inVietnam, NUMBER);
        expectError(markPaid(inVietnam, JANUARY, 100_000), "400", ErrorCode.PAYOUT_NOTHING_TO_PAY);
        setTime(IN_MARCH);
        assertThat(due(FEBRUARY)).containsExactly(Map.entry(inVietnam, 100_000), Map.entry(inNewYork, 150_000));
        view(DUE + "?month=" + JANUARY, admin)
                .andExpect(jsonPath("$.data.total_elements").value(1));
        view(DUE + "?pageSize=1&month=" + FEBRUARY, admin)
                .andExpect(jsonPath("$.data.total_elements").value(2));
    }

    @Test
    void aMonthCanBePaidOnceItEndedEverywhere() throws Exception {
        saveAccount(owner, NUMBER);
        earn(owner, 5, NOW);

        setTime(JANUARY_CAN_BE_PAID.minusNanos(1000));
        expectError(view(DUE + "?month=" + JANUARY, admin), "400", ErrorCode.BAD_REQUEST);
        expectError(markPaid(owner, JANUARY, 5), "400", ErrorCode.BAD_REQUEST);
        setTime(JANUARY_CAN_BE_PAID);

        assertThat(due(JANUARY)).hasSize(1);
        markPaid(owner, JANUARY, 5).andExpect(jsonPath("$.status").value("200"));
    }

    @Test
    void aNewTimeZoneNeitherLosesAnEarningNorPaysItTwice() throws Exception {
        saveAccount(owner, NUMBER);
        earn(owner, 100, NOW);
        Long atTheEnd = earn(owner, 20, VIETNAM_FEBRUARY);
        setTime(JANUARY_CAN_BE_PAID);
        assertThat(due(JANUARY)).containsExactly(Map.entry(owner, 120));

        setTimeZone(owner, VIETNAM);

        expectError(markPaid(owner, JANUARY, 120), "400", ErrorCode.PAYOUT_AMOUNT_CHANGED);
        markPaid(owner, JANUARY, 100).andExpect(jsonPath("$.status").value("200"));
        setTimeZone(owner, NEW_YORK);
        assertThat(due(JANUARY)).containsExactly(Map.entry(owner, 20));
        setTimeZone(owner, VIETNAM);
        setTime(IN_MARCH);
        markPaid(owner, FEBRUARY, 20).andExpect(jsonPath("$.status").value("200"));
        assertThat(jdbcTemplate.queryForObject(
                        "select payout_id from instructor_earning where id = ?", Long.class, atTheEnd))
                .isNotNull();
        setTimeZone(owner, null);
        assertThat(due(FEBRUARY)).isEmpty();
    }

    /** Chrome still uses these names, but PostgreSQL does not always know them. */
    @ParameterizedTest
    @ValueSource(strings = {"Asia/Saigon", "Asia/Calcutta", "US/Eastern"})
    void oldNamesOfTimeZonesWork(String timezone) throws Exception {
        setTimeZone(owner, timezone);
        sellAt(NOW);

        assertThat(totals(YEAR, instructor(owner))).startsWith(200_000, 0);
        setTime(IN_MARCH);
        assertThat(payable(owner)).isEqualTo(100_000);
        assertThat(due(JANUARY)).containsExactly(Map.entry(owner, 100_000));
    }

    /** In Havana, the hour after midnight on 1 November 2026 happens twice. All of it belongs to November. */
    @Test
    void theListAndThePayoutAgreeWhenMidnightHappensTwice() throws Exception {
        setTimeZone(owner, "America/Havana");
        saveAccount(owner, NUMBER);
        earn(owner, 7, LocalDateTime.of(2026, 11, 1, 4, 30));

        assertThat(due("2026-10")).isEmpty();
        expectError(markPaid(owner, "2026-10", 7), "400", ErrorCode.PAYOUT_NOTHING_TO_PAY);
        assertThat(due("2026-11")).containsExactly(Map.entry(owner, 7));
        markPaid(owner, "2026-11", 7).andExpect(jsonPath("$.status").value("200"));
    }

    // --- Order list

    @Test
    void theOrderListIncludesBothEndsOfThePeriod() throws Exception {
        UUID first = orderCreatedAt(LocalDateTime.of(2027, 1, 1, 0, 0));
        UUID last = orderCreatedAt(LocalDateTime.of(2027, 1, 31, 23, 59, 59, 500_000_000));
        UUID after = orderCreatedAt(LocalDateTime.of(2027, 2, 1, 0, 0));
        UUID withoutDate = orderCreatedAt(null);

        assertThat(found("from", "2027-01-01T00:00:00", "to", "2027-01-31T23:59:59"))
                .contains(first, last)
                .doesNotContain(after, withoutDate);
        assertThat(found("from", "2027-01-01T00:00:01")).contains(last, after).doesNotContain(first, withoutDate);
        assertThat(found("to", "2027-01-31T23:59:58")).contains(first).doesNotContain(last, after, withoutDate);
        assertThat(found("from", "2027-01-31T23:59:59", "to", "2027-01-31T23:59:59"))
                .contains(last)
                .doesNotContain(first, after);
        assertThat(found()).contains(first, last, after, withoutDate);
        for (String status : List.of("PENDING", "SUCCESS")) {
            assertThat(found("status", status, "to", "2027-01-01T00:00").contains(first))
                    .isEqualTo(status.equals("PENDING"));
        }
        assertThat(found("orderId", last.toString(), "from", "2027-01-31T23:59:59"))
                .containsExactly(last);
        assertThat(found("orderId", last.toString(), "status", "PENDING", "from", "2027-02-01T00:00"))
                .isEmpty();
    }

    @ParameterizedTest
    @CsvSource({
        ", , false",
        "Asia/Ho_Chi_Minh, , true",
        ", Asia/Ho_Chi_Minh, true",
        ", Asia/Saigon, true",
        "Asia/Ho_Chi_Minh, America/New_York, false"
    })
    void theOrderListUsesTheTimeZoneOfTheRequestOrTheAccount(
            @Nullable String ofAccount, @Nullable String ofRequest, boolean inFebruary) throws Exception {
        UUID order = orderCreatedAt(VIETNAM_FEBRUARY);
        setTimeZone(adminEmail(), ofAccount);
        String[] zone = ofRequest == null ? new String[0] : new String[] {"timezone", ofRequest};

        assertThat(found(with(zone, "from", "2027-02-01T00:00")).contains(order))
                .isEqualTo(inFebruary);
        assertThat(found(with(zone, "to", "2027-01-31T23:59:59")).contains(order))
                .isEqualTo(!inFebruary);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "2027-01-10T12:00:00Z",
                "2027-01-10T12:00:00+07:00",
                "2027-02-31T00:00:00",
                "2027-01-10 12:00:00",
                "2027-01-10T12:00:00.5",
                "1799550000",
                ""
            })
    void otherFormatsAreRefusedInTheUrl(String time) throws Exception {
        for (String path : List.of(ORDERS, COURSE, COURSE + EXPORT)) {
            expectError(
                    mockMvc.perform(get(path)
                            .param("from", time)
                            .param("to", "2027-12-31T00:00:00")
                            .with(admin)),
                    "400",
                    ErrorCode.BAD_REQUEST);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"+07:00", "GMT+7", "SystemV/PST8", "abc", ""})
    void unknownTimeZonesAreRefusedInTheUrl(String timezone) throws Exception {
        expectError(mockMvc.perform(get(ORDERS).param("timezone", timezone).with(admin)), "400", ErrorCode.BAD_REQUEST);
    }

    @Test
    void theOrderListRefusesAStartAfterTheEnd() throws Exception {
        expectError(
                mockMvc.perform(get(ORDERS)
                        .param("from", "2027-01-01T00:00:01")
                        .param("to", "2027-01-01T00:00:00")
                        .with(admin)),
                "400",
                ErrorCode.BAD_REQUEST);
    }

    // --- Helpers

    private String adminEmail() {
        return "admin-" + code;
    }

    private void setTimeZone(String email, @Nullable String timezone) {
        jdbcTemplate.update("update \"user\" set timezone = ? where email = ?", timezone, email);
    }

    private void sellAt(LocalDateTime time) throws Exception {
        setTime(time);
        pay(placeOrder(null, courseId), PAID);
    }

    private int payable(String instructor) throws Exception {
        Map<String, Object> balance = data(view(BALANCE, instructor(instructor)));
        return (int) balance.get("payable_amount");
    }

    private List<Map.Entry<String, Integer>> due(String month) throws Exception {
        return content(view(DUE + "?month=" + month, admin)).stream()
                .map(row -> Map.entry((String) row.get("email"), (Integer) row.get("amount")))
                .toList();
    }

    private UUID orderCreatedAt(@Nullable LocalDateTime time) throws Exception {
        UUID order = placeOrderAs(newStudent(), null, courseId);
        jdbcTemplate.update(
                "update orders set created_at = ? where id = ?",
                time == null ? null : time.atOffset(ZoneOffset.UTC),
                order);
        return order;
    }

    private static String[] with(String[] zone, String name, String value) {
        List<String> params = new ArrayList<>(List.of(zone));
        params.addAll(List.of(name, value));
        return params.toArray(String[]::new);
    }

    /** Finds orders with the names and values of URL parameters. */
    private List<UUID> found(String... params) throws Exception {
        Map<String, String> query = new LinkedHashMap<>();
        for (int i = 0; i < params.length; i += 2) {
            query.put(params[i], params[i + 1]);
        }
        MockHttpServletRequestBuilder request = get(ORDERS).param("pageSize", "10000");
        query.forEach(request::param);
        return content(mockMvc.perform(request.with(admin))).stream()
                .map(row -> UUID.fromString((String) row.get("id")))
                .toList();
    }
}
