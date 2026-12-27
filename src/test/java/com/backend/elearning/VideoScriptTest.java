package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Runs the script of spec 016, part A, on the tables from before it. */
class VideoScriptTest {

    private static final Path SCRIPT = Path.of("docs/sql/add_videos.sql");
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
    void itKeepsTheOldLinksAndCanRunAgain() throws Exception {
        jdbcTemplate.execute("""
                create table "user" (id bigint primary key);
                create table lecture (id bigint primary key, video_id varchar(255));
                insert into "user" values (1);
                insert into lecture values (1, 'https://res.cloudinary.com/a.mp4'), (2, null);
                """);

        jdbcTemplate.execute(Files.readString(SCRIPT));

        UUID video = UUID.randomUUID();
        jdbcTemplate.update("""
                insert into video (id, uploaded_by, file_name, content_type, size_bytes)
                values (?, 1, 'a.mp4', 'video/mp4', 10)""", video);
        jdbcTemplate.update("update lecture set video_id = ? where id = 1", video);

        jdbcTemplate.execute(Files.readString(SCRIPT));

        assertThat(jdbcTemplate.queryForObject("select old_video_url from lecture where id = 1", String.class))
                .isEqualTo("https://res.cloudinary.com/a.mp4");
        assertThat(jdbcTemplate.queryForObject("select video_id from lecture where id = 1", UUID.class))
                .isEqualTo(video);

        jdbcTemplate.execute("delete from \"user\"");
        assertThat(jdbcTemplate.queryForObject("select count(*) from video where uploaded_by is null", Long.class))
                .isEqualTo(1);
        jdbcTemplate.execute("delete from video");
        assertThat(jdbcTemplate.queryForObject("select count(*) from lecture where video_id is null", Long.class))
                .isEqualTo(2);
    }
}
