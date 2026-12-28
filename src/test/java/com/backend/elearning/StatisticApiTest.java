package com.backend.elearning;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Shared steps for the statistics (spec 016, part B). */
abstract class StatisticApiTest extends PayoutApiTest {

    protected static final String TIME = "/api/v1/statistic/time";
    protected static final String COURSE = "/api/v1/statistic/course";
    protected static final String DASHBOARD = "/api/v1/statistic/dashboard";
    protected static final String EXPORT = "/export";
    protected static final String YEAR = "?year=2027";
    protected static final String WHOLE_YEAR = "?from=2027-01-01 00:00:00&to=2027-12-31 23:59:59";

    /** Admins see the revenue of every test, and other test classes use the same database. */
    @BeforeEach
    void forgetEarlierRevenue() {
        jdbcTemplate.execute("update orders set completed_at = null");
    }

    protected List<Integer> totals(String query, RequestPostProcessor caller) throws Exception {
        List<Map<String, Object>> periods =
                data(mockMvc.perform(get(TIME + query).with(caller)));
        return periods.stream().map(period -> (Integer) period.get("total")).toList();
    }

    protected List<Map<String, Object>> courses(String query, RequestPostProcessor caller) throws Exception {
        return data(mockMvc.perform(get(COURSE + query).with(caller)));
    }

    protected Map<String, Object> dashboard(RequestPostProcessor caller) throws Exception {
        return data(mockMvc.perform(get(DASHBOARD).with(caller)));
    }

    protected static int sum(List<Integer> totals) {
        return totals.stream().mapToInt(Integer::intValue).sum();
    }

    /** Gives the student a course outside of any order. */
    protected void giveCourse(String email, Long course) {
        Long current = courseId;
        courseId = course;
        transaction.executeWithoutResult(_ -> enroll(email));
        courseId = current;
    }
}
