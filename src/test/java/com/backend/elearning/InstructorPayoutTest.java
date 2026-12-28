package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;

/** Instructors see what is unpaid and what they received (spec 013, part E). */
class InstructorPayoutTest extends PayoutApiTest {

    private static final String NUMBER = "0123499999";

    @Test
    void theBalanceSeparatesFinishedMonths() throws Exception {
        assertThat(balance(owner)).isEqualTo(Map.of("unpaid_amount", 0, "payable_amount", 0));

        saveAccount(owner, NUMBER);
        earn(owner, 1000, IN_NOVEMBER);
        markPaid(owner, "2026-11", 1000).andExpect(jsonPath("$.status").value("200"));
        earn(owner, 200, IN_DECEMBER);
        earn(owner, 30, NOW);
        earn(otherInstructor, 4, IN_DECEMBER);

        assertThat(balance(owner)).isEqualTo(Map.of("unpaid_amount", 230, "payable_amount", 200));
        assertThat(balance(otherInstructor)).isEqualTo(Map.of("unpaid_amount", 4, "payable_amount", 4));
    }

    @Test
    void theEarningsShowEachSaleWithoutTheStudent() throws Exception {
        saveAccount(owner, NUMBER);
        earn(owner, 100, IN_DECEMBER);
        markPaid(owner, "2026-12", 100).andExpect(jsonPath("$.status").value("200"));
        earn(owner, 30, NOW);
        earn(otherInstructor, 4, NOW);
        String title = jdbcTemplate.queryForObject("select title from course where id = ?", String.class, courseId);

        List<Map<String, Object>> earnings = content(view(EARNINGS, instructor(owner)));

        // Exactly these fields, so nothing about the student or the order.
        assertThat(earnings)
                .containsExactly(
                        Map.of(
                                "course_title",
                                title,
                                "final_price",
                                60,
                                "instructor_percent",
                                50,
                                "amount",
                                30,
                                "earned_at",
                                "2027-01-10T12:00:00Z",
                                "paid",
                                false),
                        Map.of(
                                "course_title",
                                title,
                                "final_price",
                                200,
                                "instructor_percent",
                                50,
                                "amount",
                                100,
                                "earned_at",
                                "2026-12-31T23:59:59Z",
                                "paid",
                                true));
    }

    @Test
    void thePayoutsAreTheOwnOnesNewestFirst() throws Exception {
        saveAccount(owner, NUMBER);
        saveAccount(otherInstructor, "9876543210");
        earn(owner, 100, IN_NOVEMBER);
        earn(owner, 20, IN_DECEMBER);
        earn(otherInstructor, 4, IN_DECEMBER);
        markPaid(owner, "2026-11", 100).andExpect(jsonPath("$.status").value("200"));
        markPaid(owner, "2026-12", 20).andExpect(jsonPath("$.status").value("200"));
        markPaid(otherInstructor, "2026-12", 4).andExpect(jsonPath("$.status").value("200"));

        assertThat(content(view(PAYOUTS, instructor(owner))))
                .containsExactly(payout("2026-12", 20), payout("2026-11", 100));
    }

    @ParameterizedTest
    @ValueSource(strings = {EARNINGS, PAYOUTS})
    void theListsHavePages(String path) throws Exception {
        saveAccount(owner, NUMBER);
        earn(owner, 100, IN_NOVEMBER);
        markPaid(owner, "2026-11", 100).andExpect(jsonPath("$.status").value("200"));
        earn(owner, 20, IN_DECEMBER);
        markPaid(owner, "2026-12", 20).andExpect(jsonPath("$.status").value("200"));

        view(path + "?pageNum=1&pageSize=1", instructor(owner))
                .andExpect(jsonPath("$.data.total_elements").value(2))
                .andExpect(jsonPath("$.data.content.length()").value(1))
                .andExpect(jsonPath("$.data.content[0].amount").value(100));
        for (String page : List.of("pageNum=-1", "pageSize=0", "pageSize=51")) {
            expectError(view(path + "?" + page, instructor(owner)), "400", ErrorCode.BAD_REQUEST);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {BALANCE, EARNINGS, PAYOUTS})
    void onlyInstructorsCanUseIt(String path) throws Exception {
        expectOnlyFor("INSTRUCTOR", HttpMethod.GET, path, "");
    }

    private Map<String, Object> balance(String instructor) throws Exception {
        return data(view(BALANCE, instructor(instructor)));
    }

    private static Map<String, Object> payout(String month, int amount) {
        return Map.of(
                "month",
                month,
                "amount",
                amount,
                "reference",
                "FT27032000001",
                "paid_at",
                "2027-01-10T12:00:00Z",
                "account_number",
                NUMBER);
    }
}
