package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Runs the script of spec 016, parts C and D, on the tables from before it. */
class ReviewScriptTest {

    private static final Path SCRIPT = Path.of("docs/sql/limit_reviews_and_widen_discussions.sql");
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
        jdbcTemplate.execute("""
                drop schema public cascade;
                create schema public;
                create table review (
                    id bigint primary key, student_id bigint, course_id bigint, status varchar(255) not null,
                    reason_refused varchar(255), created_at timestamp(6), content varchar(255));
                create table question_lecture (id bigint primary key, lecture_id bigint, description varchar(255));
                create table student_answer (id bigint primary key, question_lecture_id bigint, content varchar(255));
                create table user_answer (id bigint primary key, question_lecture_id bigint, content varchar(255));
                insert into review values
                    (1, 1, 1, 'PUBLISHED', null, '2026-01-01', 'Older'),
                    (2, 1, 1, 'UNPUBLISHED', 'Rude', '2026-01-02', 'Newest'),
                    (3, 1, 1, 'PUBLISHED', null, null, 'Without a time'),
                    (4, 2, 1, 'PUBLISHED', 'Old reason', '2026-01-03', 'Same time'),
                    (5, 2, 1, 'PUBLISHED', 'Old reason', '2026-01-03', 'Same time, higher id'),
                    (6, 1, 2, 'UNDER_REVIEW', 'Kept', '2026-01-01', 'Other course'),
                    (7, null, 1, 'PUBLISHED', null, '2026-01-01', 'No student'),
                    (8, null, 1, 'PUBLISHED', null, '2026-01-01', 'No student');
                """);
    }

    @Test
    void itKeepsTheNewestReviewAndCanRunAgain() throws Exception {
        String script = Files.readString(SCRIPT);
        String look = script.substring(script.indexOf("-- SELECT * FROM ("), script.indexOf("--\n-- Run it before"))
                .replace("-- ", "");
        assertThat(jdbcTemplate.query(look, (row, _) -> row.getLong("id"))).containsExactlyInAnyOrder(1L, 3L, 4L);

        for (int run = 0; run < 2; run++) {
            jdbcTemplate.execute(script);

            assertThat(jdbcTemplate.queryForList("select id from review order by id", Long.class))
                    .containsExactly(2L, 5L, 6L, 7L, 8L);
            assertThat(jdbcTemplate.queryForList(
                            "select reason_refused from review where reason_refused is not null order by id",
                            String.class))
                    .isEqualTo(List.of("Rude", "Kept"));
        }
    }

    @Test
    void afterItASecondReviewIsRefusedAndLongTextsFit() throws Exception {
        jdbcTemplate.execute(Files.readString(SCRIPT));

        assertThatThrownBy(() -> jdbcTemplate.execute(
                        "insert into review (id, student_id, course_id, status) values (9, 1, 1, 'UNDER_REVIEW')"))
                .isInstanceOf(DataIntegrityViolationException.class);
        jdbcTemplate.execute("update review set content = repeat('a', 2000)");
        jdbcTemplate.execute("""
                insert into question_lecture values (1, 1, repeat('a', 5000));
                insert into student_answer values (1, 1, repeat('a', 5000));
                insert into user_answer values (1, 1, repeat('a', 5000));
                """);
    }
}
