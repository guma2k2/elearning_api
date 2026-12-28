package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.payment.api.PaymentCompletedEvent;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Revenue over time and by course (spec 016, B1 to B3). */
class RevenueStatisticsTest extends StatisticApiTest {

    private static final String CANCELLED = "24";
    private static final String SUSPECTED = "07";

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    // --- What counts

    @Test
    void theExampleOfTheSpec() throws Exception {
        String instructor = owner;
        Long first = priced(126_000);
        Long second = newCourseOf(instructor, 270_000);
        String otherBuyer = otherStudent;
        pay(placeOrder(null, first, second), PAID);

        setTime(LocalDateTime.of(2027, 2, 3, 10, 0));
        UUID orderB = placeOrderAs(otherBuyer, null, first, second);
        giveCourse(otherBuyer, first);
        pay(orderB, PAID);

        assertThat(payment(orderB).getRefundAmount()).isEqualTo(126_000);
        for (RequestPostProcessor caller : List.of(admin, instructor(instructor))) {
            assertThat(totals(YEAR, caller)).hasSize(12).startsWith(396_000, 270_000, 0);
            assertThat(courses("?from=2027-01-01T00:00:00&to=2027-02-28T23:59:59", caller))
                    .extracting(row -> row.get("course_id"), row -> row.get("quantity"), row -> row.get("price"))
                    .containsExactly(row(second, 2, 540_000), row(first, 1, 126_000));
        }
        assertThat(dashboard(instructor(instructor))).containsEntry("total_orders", 2);
    }

    @Test
    void onlySuccessfulOrdersCount() throws Exception {
        placeOrder(null, courseId);
        assertNoRevenue();
        pay(placeOrder(null, courseId), CANCELLED);
        assertNoRevenue();
        UUID suspected = placeOrder(null, courseId);
        pay(suspected, SUSPECTED);
        assertNoRevenue();

        send(put("/api/v1/admin/payments/{id}/review", payment(suspected).getId()), "{\"decision\": \"ACCEPT\"}", admin)
                .andExpect(jsonPath("$.status").value("204"));
        waitUntilEventsAreHandled();

        assertThat(sum(totals(YEAR, admin))).isEqualTo(200_000);
        assertThat(sum(totals(YEAR, instructor(owner)))).isEqualTo(200_000);
    }

    @Test
    void anOrderOf0IsASaleWithoutRevenue() throws Exception {
        createCoupon(code, 100, null);
        placeOrder(code, courseId);
        waitUntilEventsAreHandled();

        assertThat(sum(totals(YEAR, admin))).isZero();
        assertThat(courses(WHOLE_YEAR, admin))
                .singleElement()
                .satisfies(row -> assertThat(row).containsEntry("quantity", 1).containsEntry("price", 0));
        assertThat(dashboard(instructor(owner))).containsEntry("total_orders", 1);
    }

    @Test
    void aFullyRefundedOrderChangesNothing() throws Exception {
        UUID refunded = placeOrder(null, courseId);
        pay(placeOrder(null, courseId), PAID);
        List<Map<String, Object>> before = courses(WHOLE_YEAR, admin);
        assertThat(before).hasSize(1);

        pay(refunded, PAID);
        assertThat(payment(refunded).getRefundAmount()).isEqualTo(200_000);
        assertUnchanged(before);

        mockMvc.perform(put(
                                "/api/v1/admin/payments/{id}/refunded",
                                payment(refunded).getId())
                        .with(admin))
                .andExpect(jsonPath("$.status").value("204"));
        assertUnchanged(before);
    }

    private void assertUnchanged(List<Map<String, Object>> courses) throws Exception {
        assertThat(courses(WHOLE_YEAR, admin)).isEqualTo(courses);
        assertThat(sum(totals(YEAR, admin))).isEqualTo(200_000);
        assertThat(dashboard(instructor(owner))).containsEntry("total_orders", 1);
    }

    // --- When it counts

    @Test
    void anOrderBelongsToTheMonthInWhichItSucceeded() throws Exception {
        setTime(LocalDateTime.of(2027, 1, 31, 23, 58));
        UUID order = placeOrder(null, courseId);
        setTime(LocalDateTime.of(2027, 2, 1, 0, 1));
        pay(order, PAID);

        assertThat(totals(YEAR, admin)).startsWith(0, 200_000, 0);
        assertThat(totals(YEAR + "&month=2", instructor(owner))).startsWith(200_000, 0);
        assertThat(order(order).getCompletedAt()).isEqualTo(Instant.parse("2027-02-01T00:01:00Z"));
        assertThat(earningsOf(owner).getFirst().get("earned_at"))
                .isEqualTo(Timestamp.from(Instant.parse("2027-02-01T00:01:00Z")));
    }

    @Test
    void bothEndsOfThePeriodAreIncluded() throws Exception {
        setTime(LocalDateTime.of(2027, 1, 31, 23, 59, 59, 500_000_000));
        pay(placeOrder(null, courseId), PAID);

        assertThat(courses("?from=2027-01-31T23:59:59&to=2027-01-31T23:59:59", admin))
                .hasSize(1);
        assertThat(courses("?from=2027-01-01T00:00:00&to=2027-01-31T23:59:58", admin))
                .isEmpty();
        assertThat(courses("?from=2027-02-01T00:00:00&to=2027-02-28T00:00:00", admin))
                .isEmpty();
    }

    @Test
    void everyTotalOfTheYearIsTheSame() throws Exception {
        for (LocalDateTime time : List.of(
                LocalDateTime.of(2027, 1, 1, 0, 0),
                LocalDateTime.of(2027, 6, 30, 12, 0),
                LocalDateTime.of(2027, 12, 31, 23, 59, 59, 999_999_000))) {
            Long course = newCourse(100_000L);
            setTime(time);
            pay(placeOrderAs(otherStudent, null, course), PAID);
        }

        List<Integer> days = new ArrayList<>();
        for (int month = 1; month <= 12; month++) {
            days.addAll(totals(YEAR + "&month=" + month, admin));
        }
        assertThat(days).hasSize(365);
        assertThat(sum(days)).isEqualTo(300_000);
        assertThat(sum(totals(YEAR, admin))).isEqualTo(300_000);
        assertThat(courses(WHOLE_YEAR, admin).stream().mapToInt(row -> (int) row.get("price")))
                .hasSize(3)
                .containsOnly(100_000);
    }

    @Test
    void everyPeriodIsListed() throws Exception {
        mockMvc.perform(get(TIME + YEAR).with(admin))
                .andExpect(jsonPath("$.data.length()").value(12))
                .andExpect(jsonPath("$.data[0].name").value("Month 1"))
                .andExpect(jsonPath("$.data[11].name").value("Month 12"));
        mockMvc.perform(get(TIME + "?year=2028&month=2").with(admin))
                .andExpect(jsonPath("$.data.length()").value(29))
                .andExpect(jsonPath("$.data[0].name").value("Day 1"))
                .andExpect(jsonPath("$.data[28].name").value("Day 29"));
        for (String year : List.of("1", "9999")) {
            assertThat(totals("?year=" + year, admin)).hasSize(12).containsOnly(0);
        }
    }

    // --- By course

    @Test
    void coursesWithTheSameRevenueAreSortedById() throws Exception {
        String instructor = owner;
        Long first = courseId;
        Long second = newCourseOf(instructor, 200_000);
        Long highest = newCourseOf(instructor, 300_000);
        // Has no sale, so it is not listed.
        newCourseOf(instructor, 200_000);

        pay(placeOrder(null, second, highest, first), PAID);

        assertThat(courses(WHOLE_YEAR, instructor(instructor)))
                .extracting(row -> row.get("course_id"), row -> row.get("quantity"), row -> row.get("price"))
                .containsExactly(row(highest, 1, 300_000), row(first, 1, 200_000), row(second, 1, 200_000));
    }

    @Test
    void instructorsOnlySeeTheirOwnCoursesOfAnOrder() throws Exception {
        String firstInstructor = owner;
        Long first = courseId;
        Long second = newCourseOf(otherInstructor, 300_000);
        String secondInstructor = jdbcTemplate.queryForObject(
                "select u.email from \"user\" u join course c on c.user_id = u.id where c.id = ?",
                String.class,
                second);

        pay(placeOrder(null, first, second), PAID);

        assertThat(sum(totals(YEAR, instructor(firstInstructor)))).isEqualTo(200_000);
        assertThat(sum(totals(YEAR, instructor(secondInstructor)))).isEqualTo(300_000);
        assertThat(courses(WHOLE_YEAR, instructor(firstInstructor)))
                .extracting(row -> row.get("course_id"))
                .containsExactly(first.intValue());
        assertThat(sum(totals(YEAR, admin))).isEqualTo(500_000);
    }

    // --- Events

    @Test
    void aRepeatedEventChangesNothing() throws Exception {
        UUID order = placeOrder(null, courseId);
        pay(order, PAID);

        setTime(NOW.plusMonths(1));
        transaction.executeWithoutResult(_ -> eventPublisher.publishEvent(new PaymentCompletedEvent(order, 200_000)));
        waitUntilEventsAreHandled();

        assertThat(order(order).getCompletedAt()).isEqualTo(utc(NOW));
        assertThat(totals(YEAR, admin)).startsWith(200_000, 0);
    }

    @RepeatedTest(3)
    void onlyOneOfTwoPaymentsAtOnceIsASale() throws Exception {
        UUID first = placeOrder(null, courseId);
        UUID second = placeOrder(null, courseId);

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<String> firstPayment = executor.submit(() -> notifyPayment(first, PAID));
            notifyPayment(second, PAID);
            firstPayment.get();
        }
        waitUntilEventsAreHandled();

        assertThat(jdbcTemplate.queryForList(
                        "select already_owned from order_detail where order_id in (?, ?)",
                        Boolean.class,
                        first,
                        second))
                .containsExactlyInAnyOrder(true, false);
        assertThat(sum(totals(YEAR, admin))).isEqualTo(200_000);
        assertThat(dashboard(instructor(owner))).containsEntry("total_orders", 1);
    }

    // --- Errors and access

    @ParameterizedTest
    @ValueSource(strings = {"", "?month=1", "?year=", "?year=abc", "?year=0", "?year=10000", "?year=2027&month=abc"})
    void invalidYearsAndMonthsAreRefused(String query) throws Exception {
        for (String path : List.of(TIME, TIME + EXPORT)) {
            expectError(mockMvc.perform(get(path + query).with(admin)), "400", ErrorCode.BAD_REQUEST);
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 13})
    void monthsOutOfRangeAreRefused(int month) throws Exception {
        for (String path : List.of(TIME, TIME + EXPORT)) {
            expectError(
                    mockMvc.perform(get(path + YEAR + "&month=" + month).with(admin)), "400", ErrorCode.INVALID_MONTH);
        }
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "",
                "?from=2027-01-01T00:00:00",
                "?to=2027-01-01T00:00:00",
                "?from=2027-01-01&to=2027-01-02",
                "?from=2027-01-01 00:00:00&to=2027-01-02T00:00:00",
                "?from=01/01/2027 00:00:00&to=2027-01-02T00:00:00",
                "?from=2027-02-01T00:00:00&to=2027-02-31T00:00:00",
                "?from=2027-01-01T00:00:01&to=2027-01-01T00:00:00"
            })
    void invalidPeriodsAreRefused(String query) throws Exception {
        for (String path : List.of(COURSE, COURSE + EXPORT)) {
            expectError(mockMvc.perform(get(path + query).with(admin)), "400", ErrorCode.BAD_REQUEST);
        }
    }

    @Test
    void onlyStaffHaveAccess() throws Exception {
        for (String path : List.of(
                DASHBOARD, TIME + YEAR, TIME + EXPORT + YEAR, COURSE + WHOLE_YEAR, COURSE + EXPORT + WHOLE_YEAR)) {
            expectError(mockMvc.perform(get(path).with(as(owner, "STUDENT"))), "403", ErrorCode.UNAUTHORIZED);
            expectError(mockMvc.perform(get(path).with(anonymous())), "401", ErrorCode.UNAUTHENTICATED);
        }
    }

    @Test
    void theOldExportsAreGone() throws Exception {
        for (String path : List.of(TIME, COURSE)) {
            expectError(
                    mockMvc.perform(post(path + EXPORT)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("[]")
                            .with(admin)),
                    "400",
                    ErrorCode.UNCATEGORIZED);
        }
    }

    private void assertNoRevenue() throws Exception {
        waitUntilEventsAreHandled();
        assertThat(sum(totals(YEAR, admin))).isZero();
        assertThat(courses(WHOLE_YEAR, admin)).isEmpty();
        assertThat(dashboard(instructor(owner))).containsEntry("total_orders", 0);
    }

    private static Tuple row(Long course, Object second, Object third) {
        return Tuple.tuple(course.intValue(), second, third);
    }
}
