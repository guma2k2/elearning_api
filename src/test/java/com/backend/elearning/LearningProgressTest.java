package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.CourseStatus;
import com.backend.elearning.course.model.QuestionType;
import com.backend.elearning.order.api.OrderCompletedEvent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.ResultActions;

/** Progress, my courses and notes (spec 014, part A). */
class LearningProgressTest extends LearningApiTest {

    private static final String ITEMS = "$.data.course.sections[0].curriculums";
    private static final String NOTES = "/api/v1/notes";

    @Autowired
    private ApplicationEventPublisher events;

    @Test
    void savingManyTimesKeepsOneRowThatTheLearningScreenShows() throws Exception {
        Long reading = addLecture(2, null, 0);
        for (int second = 1; second <= 10; second++) {
            saveLecture(lectureId, second, false).andExpect(jsonPath("$.status").value("200"));
        }
        saveLecture(reading, 7, true);

        assertThat(count("learning_lecture")).isEqualTo(2);
        learn().andExpect(jsonPath(ITEMS + "[0].watching_second").value(10))
                .andExpect(jsonPath(ITEMS + "[0].finished").value(false))
                .andExpect(jsonPath(ITEMS + "[2].watching_second").value(7))
                .andExpect(jsonPath(ITEMS + "[2].finished").value(true));
    }

    @Test
    void eachCourseOpensAtItsOwnLastItemThatIsStillVisible() throws Exception {
        updateCourse(course -> course.setStatus(CourseStatus.UNPUBLISHED));
        String firstStudent = enrolledStudent;
        String firstSlug = slug;
        String firstOwner = owner;
        Long firstSection = sectionId;
        Long firstLecture = lectureId;
        Long last = addLecture(3, null, 0);
        saveLecture(firstLecture, 12, false);
        passSeconds(60);
        saveLecture(last, 34, false);
        createCourse();
        enrolledStudent = firstStudent;
        transaction.executeWithoutResult(_ -> enroll(firstStudent));
        passSeconds(60);
        passQuiz(quizId).andExpect(jsonPath("$.status").value("200"));

        expectPosition(sectionId, quizId, "quiz", 0);
        slug = firstSlug;
        owner = firstOwner;
        expectPosition(firstSection, last, "lecture", 34);
        delete(LECTURES, last).andExpect(jsonPath("$.status").value("204"));
        expectPosition(firstSection, firstLecture, "lecture", 12);
        delete(LECTURES, firstLecture).andExpect(jsonPath("$.status").value("204"));
        learn().andExpect(jsonPath("$.data.type").value("quiz"))
                .andExpect(jsonPath("$.data.second_watched").value(0));
    }

    private void expectPosition(Long section, Long item, String type, int second) throws Exception {
        learn().andExpect(jsonPath("$.data.section_id").value(section))
                .andExpect(jsonPath("$.data.curriculum_id").value(item))
                .andExpect(jsonPath("$.data.type").value(type))
                .andExpect(jsonPath("$.data.second_watched").value(second));
    }

    @Test
    void finishedItemsStayFinished() throws Exception {
        Long reading = addLecture(2, null, 0);
        saveLecture(reading, 0, true);
        finishLecture(lectureId);
        passQuiz(quizId);

        saveLecture(reading, 0, false).andExpect(jsonPath("$.data.finished").value(true));
        saveLecture(lectureId, 1, false).andExpect(jsonPath("$.data.finished").value(true));
        submit(quizId, "[]")
                .andExpect(jsonPath("$.data.passed").value(false))
                .andExpect(jsonPath("$.data.finished").value(true));
        send(HttpMethod.PUT, LECTURES + "/" + lectureId, """
                {"title": "Longer", "number": 1, "duration": 9000, "video": "%s", "section_id": %d}""".formatted(saveVideo(owner), sectionId), instructor())
                .andExpect(jsonPath("$.status").value("200"));
        addQuestion(quizId, QuestionType.SINGLE_CHOICE, true);
        saveLecture(lectureId, 2, false);

        learn().andExpect(jsonPath(ITEMS + "[0].finished").value(true))
                .andExpect(jsonPath(ITEMS + "[1].finished").value(true))
                .andExpect(jsonPath(ITEMS + "[2].finished").value(true));
    }

    @Test
    void thePercentageCountsOnlyRequiredItems() throws Exception {
        expectPercentage(0);
        finishLecture(lectureId);
        expectPercentage(50);

        Long withoutQuestions = addQuiz(3);
        addQuestion(withoutQuestions, QuestionType.SINGLE_CHOICE, false, false);
        expectPercentage(50);
        myCourses().andExpect(jsonPath("$.data[0].course.total_lectures").value(3));

        Long added = addLecture(4, null, 0);
        expectPercentage(33);
        delete(LECTURES, added);
        expectPercentage(50);
        delete(QUIZZES, quizId);
        expectPercentage(100);
    }

    private void expectPercentage(int expected) throws Exception {
        myCourses().andExpect(jsonPath("$.data[0].percent_finished").value(expected));
    }

    @Test
    void myCoursesAreOrderedByTheLatestActivity() throws Exception {
        String learner = enrolledStudent;
        Long old = courseId;
        Long joinedFirst = nextCourse(learner, NOW.minusDays(3));
        Long joinedLater = nextCourse(learner, NOW.minusDays(2));
        Long active = nextCourse(learner, NOW.minusDays(9));
        saveLecture(lectureId, 5, false);
        Long sameTime = nextCourse(learner, NOW);

        List<Integer> ids = read(myCourses(), "$.data[*].course.id");

        // The activity of the last two is at the same time, and the one without a date was enrolled earlier.
        assertThat(ids.stream().map(Integer::longValue))
                .containsExactly(sameTime, active, joinedLater, joinedFirst, old);
        myCourses().andExpect(jsonPath("$.data[4].enrolled_at").value(nullValue()));
    }

    private Long nextCourse(String learner, LocalDateTime enrolledAt) {
        createCourse();
        enrolledStudent = learner;
        transaction.executeWithoutResult(_ -> enroll(learner));
        jdbcTemplate.update(
                "update learning_course set enrolled_at = ? where course_id = ? and student_id = ?",
                enrolledAt,
                courseId,
                studentId());
        return courseId;
    }

    @Test
    void theEnrollmentDateIsSavedForFreeAndBoughtCourses() throws Exception {
        updateCourse(course -> course.setFree(true));
        joinFreeCourse(otherStudent).andExpect(jsonPath("$.status").value("204"));
        enrolledStudent = otherStudent;
        myCourses().andExpect(jsonPath("$.data[0].enrolled_at").value("2027-01-10T12:00:00Z"));

        createCourse();
        Long buyer = findStudent(otherStudent).getId();
        transaction.executeWithoutResult(_ -> events.publishEvent(completedOrder(buyer, courseId)));
        enrolledStudent = otherStudent;
        await().untilAsserted(() ->
                myCourses().andExpect(jsonPath("$.data[0].enrolled_at").value("2027-01-10T12:00:00Z")));
    }

    private static OrderCompletedEvent completedOrder(Long buyer, Long course) {
        return new OrderCompletedEvent(UUID.randomUUID(), buyer, List.of(course));
    }

    @Test
    void theDatabaseRefusesASecondEnrollment() {
        assertThatThrownBy(() -> jdbcTemplate.update(
                        "insert into learning_course (student_id, course_id) values (?, ?)", studentId(), courseId))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void aNewDatabaseAlreadyHasEverythingFromTheScript() throws Exception {
        String before = learningSchema();
        assertThat(before)
                .contains(
                        "uk_learning_lecture_student_lecture",
                        "uk_learning_quiz_student_quiz",
                        "uk_learning_course_student_course",
                        "uk_certificate_code",
                        "uk_certificate_student_course",
                        "idx_quiz_attempt_student_quiz",
                        "question_count > 0");

        jdbcTemplate.execute(Files.readString(Path.of("docs/sql/add_learning_certificates.sql")));

        assertThat(learningSchema()).isEqualTo(before);
    }

    private String learningSchema() {
        return jdbcTemplate.queryForObject("""
                with tables as (
                    select oid from pg_class
                    where relname in ('learning_lecture', 'learning_quiz', 'learning_course', 'note', 'quiz_attempt',
                                      'certificate'))
                select string_agg(line, chr(10) order by line)
                from (
                    select conname || ' ' || pg_get_constraintdef(oid) as line
                    from pg_constraint where conrelid in (select oid from tables)
                    union all
                    select pg_get_indexdef(indexrelid) from pg_index where indrelid in (select oid from tables)
                    union all
                    select concat_ws(' ', attrelid::regclass, attname, format_type(atttypid, atttypmod), attnotnull)
                    from pg_attribute where attrelid in (select oid from tables) and attnum > 0 and not attisdropped
                ) lines""", String.class);
    }

    // --- Notes

    private enum InvalidNote {
        EMPTY("\"\"", 0),
        SPACES("\"   \"", 0),
        NULL("null", 0),
        TOO_LONG("\"" + "a".repeat(501) + "\"", 0),
        NEGATIVE_SECOND("\"Note\"", -1);

        private final String content;
        private final int second;

        InvalidNote(String content, int second) {
            this.content = content;
            this.second = second;
        }
    }

    @ParameterizedTest
    @EnumSource(InvalidNote.class)
    void invalidNotesAreRefused(InvalidNote invalid) throws Exception {
        Integer id = read(saveNote(HttpMethod.POST, null, lectureId, "\"Before\"", 3), "$.data.id");

        expectError(
                saveNote(HttpMethod.POST, null, lectureId, invalid.content, invalid.second),
                "400",
                ErrorCode.BAD_REQUEST);
        expectError(
                saveNote(HttpMethod.PUT, id, lectureId, invalid.content, invalid.second), "400", ErrorCode.BAD_REQUEST);

        assertThat(jdbcTemplate.queryForList("select content, time from note where student_id = ?", studentId()))
                .containsExactly(Map.of("content", "Before", "time", 3));
    }

    @Test
    void aNoteCanHave500Characters() throws Exception {
        String content = "a".repeat(500);

        saveNote(HttpMethod.POST, null, lectureId, "\"" + content + "\"", 0)
                .andExpect(jsonPath("$.data.content").value(content))
                .andExpect(jsonPath("$.data.lecture_title").value("First lecture"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"section", "course"})
    void notesKeepTheirOrderAndTheTitleOfADeletedLecture(String list) throws Exception {
        updateCourse(course -> course.setStatus(CourseStatus.UNPUBLISHED));
        Long earlier = addLecture(0.5f, null, 0);
        Integer third = read(saveNote(HttpMethod.POST, null, lectureId, "\"third\"", 9), "$.data.id");
        Integer second = read(saveNote(HttpMethod.POST, null, lectureId, "\"second\"", 5), "$.data.id");
        Integer fourth = read(saveNote(HttpMethod.POST, null, lectureId, "\"fourth\"", 9), "$.data.id");
        Integer first = read(saveNote(HttpMethod.POST, null, earlier, "\"first\"", 60), "$.data.id");
        String path = NOTES + "/" + list + "/" + (list.equals("section") ? sectionId : courseId);

        assertThat(noteIds(path)).containsExactly(first, second, third, fourth);
        saveNote(HttpMethod.PUT, third, lectureId, "\"changed\"", 9)
                .andExpect(jsonPath("$.data.content").value("changed"));
        delete(LECTURES, lectureId).andExpect(jsonPath("$.status").value("204"));

        assertThat(noteIds(path)).containsExactly(first, second, third, fourth);
        mockMvc.perform(get(path).with(student()))
                .andExpect(jsonPath("$.data[2].lecture_title").value("First lecture"));
    }

    private List<Integer> noteIds(String path) throws Exception {
        return read(mockMvc.perform(get(path).with(student())), "$.data[*].id");
    }

    private ResultActions saveNote(HttpMethod method, Integer id, Long lecture, String content, int second)
            throws Exception {
        return send(method, NOTES, """
                {"id": %d, "content": %s, "second": %d, "lecture_id": %d}""".formatted(id, content, second, lecture), student());
    }
}
