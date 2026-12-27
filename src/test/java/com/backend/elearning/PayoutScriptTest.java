package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Runs the script of spec 013 on a database from before it, with only the columns that the script needs. */
class PayoutScriptTest {

    private static final Path SCRIPT = Path.of("docs/sql/add_instructor_payouts.sql");
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:15");

    private static JdbcTemplate jdbcTemplate;

    @BeforeAll
    static void start() {
        POSTGRES.start();
        jdbcTemplate = new JdbcTemplate(
                new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
    }

    @AfterAll
    static void stop() {
        POSTGRES.stop();
    }

    @BeforeEach
    void createTheOldTables() {
        // The check is what Hibernate created for the two groups of spec 008.
        jdbcTemplate.execute("""
                drop schema public cascade;
                create schema public;
                create table "user" (id bigint primary key, role varchar(255));
                create table course (id bigint primary key, user_id bigint references "user" (id));
                create table orders (id uuid primary key, status varchar(255));
                create table order_detail (
                    id bigint primary key, order_id uuid references orders (id),
                    course_id bigint references course (id), final_price bigint);
                create table payment (
                    id uuid primary key default gen_random_uuid(), order_id uuid, status varchar(255), amount bigint,
                    refund_amount bigint, pay_date timestamp(6));
                create table setting (
                    key varchar(50) not null primary key check (key in ('PASSWORD_POLICY', 'ACCOUNT_LOCKOUT')),
                    value jsonb not null);
                insert into "user" values (1, 'ROLE_INSTRUCTOR'), (2, 'ROLE_ADMIN'), (3, 'ROLE_INSTRUCTOR');
                insert into course values (10, 1), (20, 2), (30, 3);
                """);
    }

    @Test
    void itRecordsTheEarningsOfSuccessfulOrdersOnce() throws Exception {
        saveOrder(1, "SUCCESS", "COMPLETED", null, 10, 99_999);
        saveOrder(2, "SUCCESS", "COMPLETED", null, 20, 1000);
        saveOrder(3, "SUCCESS", "COMPLETED", null, 30, 0);
        saveOrder(4, "FAILURE", "FAILED", null, 30, 1000);
        saveOrder(5, "PENDING", "PENDING", null, 30, 1000);
        saveOrder(6, "SUCCESS", "COMPLETED", 400L, 30, 1000);

        runScript();
        assertThat(earnings()).isEqualTo("1:1:99999:50:49999:2026-12-05 10:00:00");

        // An order that succeeded while the new version was deployed.
        saveOrder(7, "SUCCESS", "COMPLETED", null, 30, 2000);
        runScript();

        assertThat(earnings()).isEqualTo("1:1:99999:50:49999:2026-12-05 10:00:00,3:7:2000:50:1000:2026-12-05 10:00:00");
    }

    @Test
    void theOrdersToCheckByHandAreTheOnesWithAPartialRefund() throws Exception {
        saveOrder(1, "SUCCESS", "COMPLETED", null, 10, 1000);
        saveOrder(2, "SUCCESS", "COMPLETED", 400L, 10, 1000);
        saveOrder(3, "SUCCESS", "COMPLETED", 1000L, 10, 1000);
        runScript();

        String script = Files.readString(SCRIPT);
        String query = script.substring(script.indexOf("-- SELECT o.id")).replace("-- ", "");

        assertThat(jdbcTemplate.queryForList(query))
                .singleElement()
                .satisfies(row -> assertThat(row).containsEntry("refund_amount", 400L));
    }

    @Test
    void theShareCanBeSavedAfterwards() throws Exception {
        String save = "insert into setting values ('REVENUE_SHARE', '{\"instructor_percent\": 50}')";
        assertThatThrownBy(() -> jdbcTemplate.update(save)).isInstanceOf(DataIntegrityViolationException.class);

        runScript();

        assertThat(jdbcTemplate.update(save)).isEqualTo(1);
    }

    @Test
    void aBankAccountIsDeletedWithItsUserButAnEarningIsKept() throws Exception {
        saveOrder(1, "SUCCESS", "COMPLETED", null, 10, 1000);
        runScript();
        jdbcTemplate.execute("insert into \"user\" values (4, 'ROLE_INSTRUCTOR')");
        jdbcTemplate.execute("insert into payout_account values (4, 'TPBank', '0123499999', 'A', now())");

        jdbcTemplate.execute("delete from \"user\" where id = 4");

        assertThat(jdbcTemplate.queryForObject("select count(*) from payout_account", Integer.class))
                .isZero();
        jdbcTemplate.execute("update course set user_id = 3 where user_id = 1");
        assertThatThrownBy(() -> jdbcTemplate.execute("delete from \"user\" where id = 1"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private static void runScript() throws Exception {
        jdbcTemplate.execute(Files.readString(SCRIPT));
    }

    private static void saveOrder(
            int number, String status, String paymentStatus, Long refund, long course, long finalPrice) {
        String id = "00000000-0000-0000-0000-00000000000" + number;
        jdbcTemplate.update("insert into orders values (?::uuid, ?)", id, status);
        jdbcTemplate.update("insert into order_detail values (?, ?::uuid, ?, ?)", number, id, course, finalPrice);
        jdbcTemplate.update("""
                insert into payment (order_id, status, amount, refund_amount, pay_date)
                values (?::uuid, ?, ?, ?, '2026-12-05 10:00')""", id, paymentStatus, finalPrice, refund);
    }

    private static String earnings() {
        return jdbcTemplate.queryForObject("""
                select string_agg(concat_ws(':', instructor_id, order_detail_id, final_price, percent, amount, earned_at),
                                  ',' order by order_detail_id)
                from instructor_earning""", String.class);
    }
}
