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

/** Runs the script of spec 014 on a database from before it, with only the columns that the script needs. */
class LearningScriptTest {

    private static final Path SCRIPT = Path.of("docs/sql/add_learning_certificates.sql");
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
                create table student (id bigint primary key);
                create table course (id bigint primary key);
                create table lecture (id bigint primary key);
                create table quiz (id bigint primary key);
                create table note (id bigint primary key, content varchar(255));
                create table learning_course (id bigint primary key, student_id bigint, course_id bigint);
                create table learning_lecture (
                    id bigint primary key, access_time timestamp(6), finished boolean not null,
                    watching_second integer not null, lecture_id bigint, student_id bigint);
                create table learning_quiz (
                    id bigint primary key, access_time timestamp(6), finished boolean not null,
                    quiz_id bigint, student_id bigint);
                insert into student values (1), (2);
                insert into course values (1), (2);
                insert into lecture values (1), (2);
                insert into quiz values (1), (2);
                insert into learning_course values (1, 1, 1), (2, 1, 1), (3, 1, 2), (4, 2, 1);
                insert into learning_lecture values
                    (1, '2026-01-01 10:00', false, 10, 1, 1),
                    (2, '2026-01-03 10:00', false, 30, 1, 1),
                    (3, '2026-01-02 10:00', true, 20, 1, 1),
                    (4, '2026-01-01 10:00', false, 40, 2, 1),
                    (5, '2026-01-01 10:00', true, 50, 1, 2);
                insert into learning_quiz values
                    (1, '2026-01-01 10:00', true, 1, 1),
                    (2, '2026-01-02 10:00', false, 1, 1),
                    (3, '2026-01-01 10:00', false, 2, 1);
                """);
    }

    @Test
    void itMergesDuplicatesAndGivesTheSameResultAgain() throws Exception {
        runScript();

        assertThat(rows("learning_lecture", "id, finished, watching_second, watched_second, access_time::date"))
                .containsExactly("(1,t,30,0,2026-01-03)", "(4,f,40,0,2026-01-01)", "(5,t,50,0,2026-01-01)");
        assertThat(rows("learning_quiz", "id, finished, access_time::date"))
                .containsExactly("(1,f,2026-01-02)", "(3,f,2026-01-01)");
        assertThat(rows("learning_course", "id, enrolled_at")).containsExactly("(1,)", "(3,)", "(4,)");

        // A quiz that was passed in the new version is not reset by the second run.
        jdbcTemplate.execute("""
                insert into quiz_attempt (student_id, quiz_id, correct_count, question_count, passed, submitted_at)
                values (1, 1, 1, 1, true, now());
                update learning_quiz set finished = true where id = 1;
                """);
        List<String> before = rows("learning_lecture", "l");
        runScript();

        assertThat(rows("learning_lecture", "l")).isEqualTo(before);
        assertThat(rows("learning_quiz", "id, finished")).containsExactly("(1,t)", "(3,f)");
        assertThat(rows("learning_course", "id")).hasSize(3);
    }

    @Test
    void theConstraintsHoldAfterwards() throws Exception {
        runScript();
        jdbcTemplate.update("insert into note values (1, ?)", "a".repeat(500));

        for (String duplicate : List.of(
                "insert into learning_lecture values (9, now(), false, 0, 1, 1)",
                "insert into learning_quiz values (9, now(), false, 1, 1)",
                "insert into learning_course values (9, 1, 1)",
                """
                insert into quiz_attempt (student_id, quiz_id, correct_count, question_count, passed, submitted_at)
                values (1, 1, 0, 0, false, now())""")) {
            assertThatThrownBy(() -> jdbcTemplate.execute(duplicate))
                    .isInstanceOf(DataIntegrityViolationException.class);
        }
        String certificate = """
                insert into certificate
                    (code, student_id, course_id, student_name, course_title, instructor_name, issued_at)
                values (?, 1, ?, 'A', 'B', 'C', now())""";
        jdbcTemplate.update(certificate, "CODE", 1);
        assertThatThrownBy(() -> jdbcTemplate.update(certificate, "CODE", 2))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbcTemplate.update(certificate, "OTHER", 1))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private static void runScript() throws Exception {
        jdbcTemplate.execute(Files.readString(SCRIPT));
    }

    private static List<String> rows(String table, String columns) {
        return jdbcTemplate.queryForList(
                "select row(%s)::text from %s l order by id".formatted(columns, table), String.class);
    }
}
