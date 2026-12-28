package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.User;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.ResultActions;

/** Admins see whom to pay and mark payouts as paid (spec 013, part D). */
class AdminPayoutTest extends PayoutApiTest {

    private static final String DECEMBER = "2026-12";
    private static final String NOVEMBER = "2026-11";
    private static final String NUMBER = "0123499999";
    private static final String OTHER_NUMBER = "9876543210";

    // --- What is due

    @Test
    void theListIncludesEarlierUnpaidMonthsButNotTheCurrentOne() throws Exception {
        saveAccount(owner, NUMBER);
        earn(owner, 100, IN_NOVEMBER);
        earn(owner, 20, IN_DECEMBER);
        earn(owner, 3, NOW);
        earn(otherInstructor, 7, IN_DECEMBER);

        List<Map<String, Object>> due = due(DECEMBER);

        assertThat(due).hasSize(2);
        assertThat(due.getFirst())
                .isEqualTo(Map.of(
                        "instructor_id",
                        idOf(owner).intValue(),
                        "full_name",
                        "In Structor",
                        "email",
                        owner,
                        "amount",
                        120,
                        "earning_count",
                        2,
                        "account",
                        Map.of("bank_name", "TPBank", "account_number", NUMBER, "account_name", "NGUYEN VAN A")));
        assertThat(due.getLast())
                .containsEntry("email", otherInstructor)
                .containsEntry("amount", 7)
                .containsEntry("account", null);
        assertThat(due(NOVEMBER))
                .hasSize(1)
                .first()
                .satisfies(row -> assertThat(row).containsEntry("amount", 100));
        assertThat(due("2026-10")).isEmpty();
    }

    @Test
    void theListHasPages() throws Exception {
        earn(owner, 1, IN_DECEMBER);
        earn(owner, 1, IN_DECEMBER);
        earn(otherInstructor, 1, IN_DECEMBER);

        view(DUE + "?month=2026-12&pageNum=1&pageSize=1", admin)
                .andExpect(jsonPath("$.data.total_elements").value(2))
                .andExpect(jsonPath("$.data.total_pages").value(2))
                .andExpect(jsonPath("$.data.content.length()").value(1))
                .andExpect(jsonPath("$.data.content[0].email").value(otherInstructor));
        for (String page : List.of("pageNum=-1", "pageSize=0", "pageSize=51")) {
            expectError(view(DUE + "?month=2026-12&" + page, admin), "400", ErrorCode.BAD_REQUEST);
            expectError(view(ADMIN_PAYOUTS + "?" + page, admin), "400", ErrorCode.BAD_REQUEST);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "?month=", "?month=2027-01", "?month=2027-02", "?month=2026-13", "?month=12-2026"})
    void otherMonthsAreRefused(String month) throws Exception {
        expectError(view(DUE + month, admin), "400", ErrorCode.BAD_REQUEST);
    }

    @Test
    void aMonthIsFinishedInVietnamTime() throws Exception {
        earn(owner, 5, NOW);

        setTime(NOW.withDayOfMonth(31).withHour(23));
        expectError(view(DUE + "?month=2027-01", admin), "400", ErrorCode.BAD_REQUEST);
        setTime(NOW.withMonth(2).withDayOfMonth(1).withHour(0));

        assertThat(due("2027-01")).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aFormerInstructorIsStillListedAndPaid(boolean deactivated) throws Exception {
        Consumer<User> change = user -> {
            if (deactivated) {
                user.setActive(false);
            } else {
                user.setRole(ERole.ROLE_ADMIN);
            }
        };
        transaction.executeWithoutResult(_ -> change.accept(entityManager.find(User.class, idOf(owner))));
        saveAccount(owner, NUMBER);
        earn(owner, 5, IN_DECEMBER);

        assertThat(due(DECEMBER)).hasSize(1);
        markPaid(owner, DECEMBER, 5).andExpect(jsonPath("$.status").value("200"));

        assertThat(due(DECEMBER)).isEmpty();
    }

    @Test
    void theListNeedsTheSameNumberOfStatementsForMoreInstructors() throws Exception {
        saveAccount(owner, NUMBER);
        earn(owner, 5, IN_DECEMBER);
        long forOne = countStatements(DUE + "?month=2026-12");
        markPaid(owner, DECEMBER, 5).andExpect(jsonPath("$.status").value("200"));
        long historyOfOne = countStatements(ADMIN_PAYOUTS);

        for (int i = 0; i < 10; i++) {
            createCourse();
            saveAccount(owner, NUMBER);
            earn(owner, 5, IN_NOVEMBER);
        }
        assertThat(due(DECEMBER)).hasSize(10);
        assertThat(countStatements(DUE + "?month=2026-12")).isEqualTo(forOne);

        for (Map<String, Object> row : due(DECEMBER)) {
            markPaid(admin, ((Number) row.get("instructor_id")).longValue(), DECEMBER, 5);
        }
        assertThat(history()).hasSize(11);
        assertThat(countStatements(ADMIN_PAYOUTS)).isEqualTo(historyOfOne);
    }

    // --- Marking as paid

    @Test
    void aPayoutCoversEverythingUpToTheMonth() throws Exception {
        saveAccount(owner, NUMBER);
        Long november = earn(owner, 100, IN_NOVEMBER);
        Long december = earn(owner, 20, IN_DECEMBER);
        Long current = earn(owner, 3, NOW);
        Long ofAnother = earn(otherInstructor, 7, IN_DECEMBER);

        Map<String, Object> payout = data(markPaid(owner, DECEMBER, 120));

        Long payoutId = ((Number) payout.get("id")).longValue();
        assertThat(payout)
                .containsEntry("instructor_id", idOf(owner).intValue())
                .containsEntry("full_name", "In Structor")
                .containsEntry("email", owner)
                .containsEntry("month", DECEMBER)
                .containsEntry("amount", 120)
                .containsEntry("reference", "FT27032000001")
                .containsEntry("paid_at", "2027-01-10T12:00:00Z")
                .containsEntry("paid_by", adminId.intValue())
                .containsEntry(
                        "account",
                        Map.of("bank_name", "TPBank", "account_number", NUMBER, "account_name", "NGUYEN VAN A"));
        assertThat(history()).containsExactly(payout);
        assertThat(List.of(payoutOf(november), payoutOf(december))).containsOnly(payoutId);
        assertThat(payoutOf(current)).isNull();
        assertThat(payoutOf(ofAnother)).isNull();
        assertThat(due(DECEMBER)).extracting(row -> row.get("email")).containsExactly(otherInstructor);
    }

    @Test
    void theNewestPayoutComesFirst() throws Exception {
        saveAccount(owner, NUMBER);
        earn(owner, 1, IN_NOVEMBER);
        earn(owner, 2, IN_DECEMBER);

        markPaid(owner, NOVEMBER, 1).andExpect(jsonPath("$.status").value("200"));
        setTime(NOW.plusHours(1));
        markPaid(owner, DECEMBER, 2).andExpect(jsonPath("$.status").value("200"));

        assertThat(history()).extracting(row -> row.get("month")).containsExactly(DECEMBER, NOVEMBER);
    }

    @Test
    void theHistoryKeepsTheAccountThatWasPaid() throws Exception {
        saveAccount(owner, NUMBER);
        earn(owner, 5, IN_DECEMBER);
        markPaid(owner, DECEMBER, 5).andExpect(jsonPath("$.status").value("200"));

        saveAccount(owner, OTHER_NUMBER);

        assertThat(history())
                .singleElement()
                .satisfies(row -> assertThat(row.get("account"))
                        .hasToString("{bank_name=TPBank, account_number=" + NUMBER + ", account_name=NGUYEN VAN A}"));
    }

    @ParameterizedTest
    @ValueSource(ints = {119, 121, 123})
    void anotherAmountIsRefused(int amount) throws Exception {
        saveAccount(owner, NUMBER);
        earn(owner, 100, IN_NOVEMBER);
        earn(owner, 20, IN_DECEMBER);
        earn(owner, 3, NOW);

        ResultActions result = markPaid(owner, DECEMBER, amount);

        expectError(result, "400", ErrorCode.PAYOUT_AMOUNT_CHANGED);
        result.andExpect(jsonPath("$.message").value("The amount to pay is now 120"));
        assertNothingPaid();
    }

    @Test
    void nothingToPayAMissingAccountAndAnUnknownInstructorAreRefused() throws Exception {
        earn(owner, 3, NOW);
        ResultActions nothing = markPaid(owner, DECEMBER, 3);
        expectError(nothing, "400", ErrorCode.PAYOUT_NOTHING_TO_PAY);
        nothing.andExpect(jsonPath("$.message").value("Instructor %d has nothing to be paid".formatted(idOf(owner))));

        earn(owner, 5, IN_DECEMBER);
        ResultActions missing = markPaid(owner, DECEMBER, 5);
        expectError(missing, "400", ErrorCode.PAYOUT_ACCOUNT_MISSING);
        missing.andExpect(jsonPath("$.message").value("Instructor %d has no bank account".formatted(idOf(owner))));

        expectError(markPaid(admin, UNKNOWN_ID, DECEMBER, 5), "400", ErrorCode.USER_NOT_FOUND);
        assertNothingPaid();
    }

    @Test
    void missingAndInvalidFieldsAreRefused() throws Exception {
        saveAccount(owner, NUMBER);
        earn(owner, 5, IN_DECEMBER);
        String id = "\"instructor_id\": " + idOf(owner);
        String month = "\"month\": \"2026-12\"";
        String amount = "\"amount\": 5";
        String reference = "\"reference\": \"FT1\"";

        for (List<String> fields : List.of(
                List.of(month, amount, reference),
                List.of(id, amount, reference),
                List.of(id, month, reference),
                List.of(id, month, amount),
                List.of(id, "\"month\": \"2027-01\"", amount, reference),
                List.of(id, "\"month\": \"2026-13\"", amount, reference),
                List.of(id, "\"month\": \"\"", amount, reference),
                List.of(id, month, "\"amount\": 5.5", reference),
                List.of(id, month, "\"amount\": null", reference),
                List.of(id, month, amount, "\"reference\": \"  \""),
                List.of(id, month, amount, "\"reference\": \"" + "a".repeat(101) + "\""))) {
            String json = "{" + String.join(", ", fields) + "}";
            expectError(send(post(ADMIN_PAYOUTS), json, admin), "400", ErrorCode.BAD_REQUEST);
        }

        assertNothingPaid();
    }

    @Test
    void onlyAdminsCanUseIt() throws Exception {
        expectOnlyFor("ADMIN", HttpMethod.GET, DUE + "?month=2026-12", "");
        expectOnlyFor("ADMIN", HttpMethod.GET, ADMIN_PAYOUTS, "");
        expectOnlyFor(
                "ADMIN",
                HttpMethod.POST,
                ADMIN_PAYOUTS,
                "{\"instructor_id\": 1, \"month\": \"2026-12\", \"amount\": 5, \"reference\": \"FT1\"}");
    }

    // --- Requests at the same time

    @RepeatedTest(3)
    void onlyOneOfTwoAdminsPays() throws Exception {
        saveAccount(owner, NUMBER);
        earn(owner, 100, IN_NOVEMBER);
        earn(owner, 20, IN_DECEMBER);

        List<String> errors =
                errorsWhenSentAtOnce(() -> markPaid(owner, DECEMBER, 120), () -> markPaid(owner, DECEMBER, 120));

        assertThat(errors).containsExactlyInAnyOrder(null, ErrorCode.PAYOUT_NOTHING_TO_PAY.getCode());
        assertThat(count("payout")).isEqualTo(1);
    }

    @RepeatedTest(3)
    void twoAdminsWhoPayDifferentMonthsDoNotPayAnEarningTwice() throws Exception {
        saveAccount(owner, NUMBER);
        earn(owner, 100, IN_NOVEMBER);
        earn(owner, 20, IN_DECEMBER);

        List<String> errors =
                errorsWhenSentAtOnce(() -> markPaid(owner, NOVEMBER, 100), () -> markPaid(owner, DECEMBER, 120));

        assertThat(errors.getFirst()).isIn(null, ErrorCode.PAYOUT_NOTHING_TO_PAY.getCode());
        assertThat(errors.getLast()).isIn(null, ErrorCode.PAYOUT_AMOUNT_CHANGED.getCode());
        assertThat(errors).containsOnlyOnce((String) null);
        assertThat(jdbcTemplate.queryForObject("select sum(amount) from payout", Long.class))
                .isEqualTo(jdbcTemplate.queryForObject(
                        "select sum(amount) from instructor_earning where payout_id is not null", Long.class));
    }

    /** An order from the last second of the month can be saved after the admin's request read the earnings. */
    @Test
    void anEarningThatArrivesDuringThePayoutStaysUnpaid() throws Exception {
        saveAccount(owner, NUMBER);
        Long counted = earn(owner, 100, IN_DECEMBER);

        Long late;
        ResultActions result;
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Long> lateId = new ArrayList<>();
            Future<ResultActions> response = transaction.execute(_ -> {
                jdbcTemplate.queryForList("select id from instructor_earning where id = ? for update", counted);
                Future<ResultActions> sent = executor.submit(() -> markPaid(owner, DECEMBER, 100));
                await().atMost(Duration.ofSeconds(10))
                        .until(() -> jdbcTemplate.queryForObject(
                                        "select count(distinct pid) from pg_locks where not granted", Integer.class)
                                == 1);
                try {
                    lateId.add(
                            executor.submit(() -> earn(owner, 7, IN_DECEMBER)).get());
                } catch (Exception ex) {
                    throw new AssertionError(ex);
                }
                return sent;
            });
            result = response.get();
            late = lateId.getFirst();
        }

        result.andExpect(jsonPath("$.status").value("200"));
        assertThat(payoutOf(counted)).isNotNull();
        assertThat(payoutOf(late)).isNull();
        assertThat(due(DECEMBER))
                .singleElement()
                .satisfies(row -> assertThat(row).containsEntry("amount", 7));
    }

    @RepeatedTest(3)
    void anOrderDuringThePayoutBelongsToTheCurrentMonth() throws Exception {
        saveAccount(owner, NUMBER);
        Long december = earn(owner, 100, IN_DECEMBER);
        UUID order = placeOrder(null, courseId);

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<ResultActions> payout = executor.submit(() -> markPaid(owner, DECEMBER, 100));
            notifyPayment(order, PAID);
            payout.get().andExpect(jsonPath("$.status").value("200"));
        }
        waitUntilEventsAreHandled();

        assertThat(payoutOf(december)).isNotNull();
        assertThat(earningsOf(owner)).hasSize(2);
        assertThat(earningsOf(owner).getLast())
                .containsEntry("amount", 100_000L)
                .containsEntry("payout_id", null);
    }

    private List<Map<String, Object>> due(String month) throws Exception {
        return content(view(DUE + "?month=" + month, admin));
    }

    private List<Map<String, Object>> history() throws Exception {
        return content(view(ADMIN_PAYOUTS, admin));
    }

    private Long payoutOf(Long earningId) {
        return jdbcTemplate.queryForObject(
                "select payout_id from instructor_earning where id = ?", Long.class, earningId);
    }

    private long countStatements(String path) throws Exception {
        Statistics statistics = entityManager
                .getEntityManagerFactory()
                .unwrap(SessionFactory.class)
                .getStatistics();
        statistics.setStatisticsEnabled(true);
        try {
            statistics.clear();
            view(path, admin).andExpect(jsonPath("$.status").value("200"));
            return statistics.getPrepareStatementCount();
        } finally {
            statistics.setStatisticsEnabled(false);
        }
    }
}
