package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Runs the script of spec 016, part B, on a database from before it, with only the columns that the script needs. */
class RevenueScriptTest {

    private static final Path SCRIPT = Path.of("docs/sql/add_revenue_statistics.sql");
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:15");
    private static final String PAID_AT = "2026-11-30 23:59:00";
    private static final String EARNED_AT = "2026-12-01 00:00:10";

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
        jdbcTemplate.execute("""
                drop schema public cascade;
                create schema public;
                create table orders (id bigint primary key, status varchar(255));
                create table order_detail (id bigint primary key, order_id bigint, final_price bigint);
                create table payment (
                    id bigint generated always as identity primary key, order_id bigint, status varchar(255),
                    amount bigint, refund_amount bigint, pay_date timestamp(6));
                create table instructor_earning (order_detail_id bigint, earned_at timestamp(6));
                """);
    }

    @Test
    void itFillsOldOrdersAndCanRunAgain() throws Exception {
        saveOrder(1, "SUCCESS", "COMPLETED", 1000, null);
        saveDetail(10, 1, 1000, true);
        // A course of an admin has no earning.
        saveOrder(2, "SUCCESS", "COMPLETED", 1000, null);
        saveDetail(20, 2, 1000, false);
        saveOrder(3, "SUCCESS", "COMPLETED", 1000, 1000L);
        saveDetail(30, 3, 1000, false);
        saveOrder(4, "SUCCESS", "COMPLETED", 1000, 400L);
        saveDetail(40, 4, 600, true);
        saveDetail(41, 4, 400, false);
        saveOrder(5, "SUCCESS", "COMPLETED", 0, null);
        saveDetail(50, 5, 0, false);
        saveOrder(6, "FAILURE", "FAILED", 1000, null);
        saveDetail(60, 6, 1000, false);

        runScript();
        assertThat(completedAt()).isEqualTo("1:%2$s,2:%1$s,3:%1$s,4:%2$s,5:%1$s".formatted(PAID_AT, EARNED_AT));
        assertThat(alreadyOwned()).containsExactly(30L, 41L);
        assertThat(ordersToCheck()).isEmpty();

        // An order that succeeded while the new version was deployed.
        saveOrder(7, "SUCCESS", "COMPLETED", 1000, null);
        saveDetail(70, 7, 1000, true);
        runScript();

        assertThat(completedAt()).isEqualTo("1:%2$s,2:%1$s,3:%1$s,4:%2$s,5:%1$s,7:%2$s".formatted(PAID_AT, EARNED_AT));
        assertThat(alreadyOwned()).containsExactly(30L, 41L);
        assertThat(ordersToCheck()).isEmpty();
    }

    @Test
    void ordersItCannotDecideAreFoundByTheCheck() throws Exception {
        // One of these two courses was refunded, but neither has an earning.
        saveOrder(1, "SUCCESS", "COMPLETED", 1000, 400L);
        saveDetail(10, 1, 600, false);
        saveDetail(11, 1, 400, false);
        saveOrder(2, "SUCCESS", "FAILED", 1000, null);
        saveDetail(20, 2, 1000, false);
        saveOrder(3, "SUCCESS", "COMPLETED", 1000, null);
        saveDetail(30, 3, 1000, true);

        runScript();

        assertThat(alreadyOwned()).isEmpty();
        assertThat(ordersToCheck()).containsExactlyInAnyOrder(1L, 2L);
    }

    private static void runScript() throws Exception {
        jdbcTemplate.execute(Files.readString(SCRIPT));
    }

    private static List<Long> ordersToCheck() throws Exception {
        String script = Files.readString(SCRIPT);
        String query = script.substring(script.indexOf("-- SELECT o.id")).replace("-- ", "");
        return jdbcTemplate.query(query, (row, _) -> row.getLong("id"));
    }

    private static void saveOrder(long id, String status, String paymentStatus, long amount, Long refund) {
        jdbcTemplate.update("insert into orders values (?, ?)", id, status);
        jdbcTemplate.update("""
                insert into payment (order_id, status, amount, refund_amount, pay_date)
                values (?, ?, ?, ?, ?::timestamp)""", id, paymentStatus, amount, refund, PAID_AT);
    }

    private static void saveDetail(long id, long order, long finalPrice, boolean earned) {
        jdbcTemplate.update(
                "insert into order_detail (id, order_id, final_price) values (?, ?, ?)", id, order, finalPrice);
        if (earned) {
            jdbcTemplate.update("insert into instructor_earning values (?, ?::timestamp)", id, EARNED_AT);
        }
    }

    private static String completedAt() {
        return jdbcTemplate.queryForObject("""
                select string_agg(concat_ws(':', id, completed_at), ',' order by id)
                from orders where completed_at is not null""", String.class);
    }

    private static List<Long> alreadyOwned() {
        return jdbcTemplate.queryForList("select id from order_detail where already_owned order by id", Long.class);
    }
}
