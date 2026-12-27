package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.ResultActions;

/** Counting the watched seconds of videos (spec 014, part C). */
class WatchedTimeTest extends LearningApiTest {

    @ParameterizedTest
    @CsvSource({"50, 10", "60, 20", "95, 20", "20, 0"})
    void aSaveAddsAtMostWhatCouldBeWatched(int position, int added) throws Exception {
        Long lecture = watched(100, 40, 40);

        passSeconds(10);

        saveLecture(lecture, position, false)
                .andExpect(jsonPath("$.data.watched_second").value(40 + added))
                .andExpect(jsonPath("$.data.watching_second").value(position))
                .andExpect(jsonPath("$.data.finished").value(false));
    }

    private Long watched(int duration, int position, int watched) {
        Long lecture = addLecture(3, videoId, duration);
        jdbcTemplate.update("""
                insert into learning_lecture
                    (student_id, lecture_id, access_time, finished, watching_second, watched_second)
                values (?, ?, ?, false, ?, ?)""", studentId(), lecture, time, position, watched);
        return lecture;
    }

    @Test
    void theLastPositionAloneDoesNotFinishALecture() throws Exception {
        for (int i = 0; i < 2; i++) {
            saveLecture(lectureId, 125, true)
                    .andExpect(jsonPath("$.data.finished").value(false))
                    .andExpect(jsonPath("$.data.watching_second").value(125))
                    .andExpect(jsonPath("$.data.watched_second").value(0));
            passSeconds(600);
        }
    }

    @Test
    void aLongBreakCountsAsTwoMinutes() throws Exception {
        Long lecture = addLecture(3, videoId, 1000);
        saveLecture(lecture, 0, false);
        passSeconds(10);
        saveLecture(lecture, 10, false);

        passSeconds(24 * 60 * 60);

        saveLecture(lecture, 500, false)
                .andExpect(jsonPath("$.data.watched_second").value(130));
    }

    @ParameterizedTest
    @CsvSource({"89, false", "90, true"})
    void ninetyPercentFinishesALecture(int position, boolean finished) throws Exception {
        Long lecture = watched(100, 80, 80);
        passSeconds(10);

        saveLecture(lecture, position, false)
                .andExpect(jsonPath("$.data.finished").value(finished));
    }

    @ParameterizedTest
    @CsvSource({"false, 125", "true, 0"})
    void aLectureWithoutATimedVideoIsFinishedByTheClient(boolean withVideo, int duration) throws Exception {
        Long lecture = addLecture(3, withVideo ? videoId : null, duration);

        saveLecture(lecture, 500, false)
                .andExpect(jsonPath("$.data.finished").value(false))
                .andExpect(jsonPath("$.data.watching_second").value(500));
        saveLecture(lecture, 0, true).andExpect(jsonPath("$.data.finished").value(true));
    }

    @Test
    void thePositionIsValidated() throws Exception {
        expectError(saveLecture(lectureId, -1, false), "400", ErrorCode.BAD_REQUEST);
        assertThat(count("learning_lecture")).isZero();

        saveLecture(lectureId, 999, false)
                .andExpect(jsonPath("$.data.watching_second").value(125));
    }

    @Test
    void aNewDurationIsUsedAtTheNextSave() throws Exception {
        Long lecture = watched(100, 50, 50);

        saveVideo(HttpMethod.PUT, "/" + lecture, quoted(videoId), 50)
                .andExpect(jsonPath("$.status").value("200"));

        assertThat(jdbcTemplate.queryForObject(
                        "select finished from learning_lecture where lecture_id = ?", Boolean.class, lecture))
                .isFalse();
        saveLecture(lecture, 50, false).andExpect(jsonPath("$.data.finished").value(true));
    }

    @Test
    void aVideoNeedsADuration() throws Exception {
        for (ResultActions refused : new ResultActions[] {
            saveVideo(HttpMethod.POST, "", quoted(videoId), 0),
            saveVideo(HttpMethod.PUT, "/" + lectureId, quoted(videoId), 0)
        }) {
            expectError(refused, "400", ErrorCode.BAD_REQUEST);
        }
        assertThat(jdbcTemplate.queryForList(
                        "select duration from lecture where section_id = ?", Integer.class, sectionId))
                .containsExactly(125);

        for (String none : new String[] {"null", "\" \""}) {
            saveVideo(HttpMethod.POST, "", none, 0)
                    .andExpect(jsonPath("$.status").value("200"));
        }
    }

    private static String quoted(UUID id) {
        return "\"%s\"".formatted(id);
    }

    private ResultActions saveVideo(HttpMethod method, String id, String video, int duration) throws Exception {
        return send(method, LECTURES + id, """
                {"title": "Lecture", "number": 3, "duration": %d, "video": %s, "section_id": %d}""".formatted(duration, video, sectionId), instructor());
    }
}
