package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** Runs the script of spec 019 on the tables from before it. */
class MediaStorageScriptTest {

    private static final Path VIDEO_SCRIPT = Path.of("docs/sql/add_videos.sql");
    private static final Path SCRIPT = Path.of("docs/sql/add_media_storage.sql");

    private final TestDatabase postgres = new TestDatabase();
    private final UUID video = UUID.randomUUID();
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void createTheOldTables() throws Exception {
        postgres.start();
        jdbcTemplate = new JdbcTemplate(
                new DriverManagerDataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword()));
        jdbcTemplate.execute("""
                create table "user" (id bigint primary key);
                create table lecture (id bigint primary key, video_id varchar(255));
                create table setting (
                    key varchar(50) primary key constraint setting_key_check check (key in ('NOTIFICATION')));
                insert into "user" values (1);
                insert into lecture values (1, null);
                """);
        jdbcTemplate.execute(Files.readString(VIDEO_SCRIPT));
        jdbcTemplate.update("""
                insert into video (id, uploaded_by, file_name, content_type, size_bytes)
                values (?, 1, 'a.mp4', 'video/mp4', 10)""", video);
        jdbcTemplate.update("update lecture set video_id = ?", video);
    }

    @AfterEach
    void stop() {
        postgres.stop();
    }

    @Test
    void itKeepsTheVideosAndCanRunAgain() throws Exception {
        jdbcTemplate.execute(Files.readString(SCRIPT));
        jdbcTemplate.update("""
                insert into media (id, type, content_type, size_bytes) values (?, 'FILE', ?, 10)""", UUID.randomUUID(), "a".repeat(255));
        jdbcTemplate.execute(Files.readString(SCRIPT));

        assertThat(jdbcTemplate.queryForObject("select type from media where id = ?", String.class, video))
                .isEqualTo("VIDEO");
        assertThat(jdbcTemplate.queryForObject("select count(*) from media", Long.class))
                .isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject("select to_regclass('public.video')", String.class))
                .isNull();
        assertThat(jdbcTemplate.queryForObject("select video_id from lecture", UUID.class))
                .isEqualTo(video);
        jdbcTemplate.execute("insert into setting values ('MEDIA_STORAGE')");
        jdbcTemplate.execute("delete from media");
        assertThat(jdbcTemplate.queryForObject("select count(*) from lecture where video_id is null", Long.class))
                .isEqualTo(1);
    }

    @Test
    void itStopsWhenTheNewTableAlreadyExists() throws Exception {
        jdbcTemplate.execute("create table media (id uuid primary key)");
        String script = Files.readString(SCRIPT);

        assertThatThrownBy(() -> jdbcTemplate.execute(script)).hasMessageContaining("both exist");

        assertThat(jdbcTemplate.queryForObject("select count(*) from video", Long.class))
                .isEqualTo(1);
    }
}
