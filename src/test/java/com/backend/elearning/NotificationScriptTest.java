package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Runs the script of spec 015 on a database from before it, with only the columns that the script needs. */
class NotificationScriptTest {

    private static final Path SCRIPT = Path.of("docs/sql/add_notifications.sql");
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

    @Test
    void itCanRunTwiceOnAnOldDatabase() throws Exception {
        // The check is what Hibernate created for the groups before spec 015.
        jdbcTemplate.execute("""
                create table student (id bigint primary key);
                create table "user" (id bigint primary key);
                create table setting (
                    key varchar(50) not null primary key
                        check (key in ('PASSWORD_POLICY', 'ACCOUNT_LOCKOUT', 'REVENUE_SHARE')),
                    value jsonb not null);
                insert into student values (5);
                insert into "user" values (5);
                """);
        String saveSettings = "insert into setting values ('NOTIFICATION', '{}')";
        assertThatThrownBy(() -> jdbcTemplate.update(saveSettings)).isInstanceOf(DataIntegrityViolationException.class);

        runScript();
        save("5, null", "question:1");
        save("null, 5", "question:1");
        runScript();

        assertThat(jdbcTemplate.update(saveSettings)).isEqualTo(1);
        assertThat(count()).isEqualTo(2);
        for (String account : new String[] {"5, null", "null, 5", "5, 5", "null, null"}) {
            assertThatThrownBy(() -> save(account, "question:1")).isInstanceOf(DataIntegrityViolationException.class);
        }
        jdbcTemplate.execute("delete from \"user\" where id = 5");
        assertThat(count()).isEqualTo(1);
    }

    private static void runScript() throws Exception {
        jdbcTemplate.execute(Files.readString(SCRIPT));
    }

    private static void save(String account, String eventKey) {
        jdbcTemplate.update("""
                insert into notification (student_id, user_id, type, event_key, data, in_app)
                values (%s, 'NEW_QUESTION', ?, '{}', true)""".formatted(account), eventKey);
    }

    private static int count() {
        return jdbcTemplate.queryForObject("select count(*) from notification", Integer.class);
    }
}
