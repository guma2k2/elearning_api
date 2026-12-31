package com.backend.elearning;

import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import com.backend.elearning.common.util.UtcClock;
import com.backend.elearning.course.model.Answer;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.course.model.Question;
import com.backend.elearning.course.model.QuestionType;
import com.backend.elearning.course.model.Quiz;
import com.backend.elearning.course.model.Section;
import com.backend.elearning.media.model.StoredMedia;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Shared steps for learning (spec 014), at a time that the test can set. The course has a video of 125 seconds and a quiz
 * with one question.
 */
abstract class LearningApiTest extends CourseApiTest {

    protected static final LocalDateTime NOW = LocalDateTime.of(2027, 1, 10, 12, 0);
    protected static final RequestPostProcessor ADMIN = as("admin", "ADMIN");
    protected static final String LECTURES = "/api/v1/admin/lectures";
    protected static final String QUIZZES = "/api/v1/admin/quizzes";

    @MockitoSpyBean
    protected UtcClock clock;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    protected LocalDateTime time;

    @BeforeEach
    void startAtAFixedTime() {
        setTime(NOW);
    }

    protected void setTime(LocalDateTime newTime) {
        time = newTime;
        doReturn(utc(newTime)).when(clock).now();
    }

    protected void passSeconds(long seconds) {
        setTime(time.plusSeconds(seconds));
    }

    protected RequestPostProcessor student() {
        return as(enrolledStudent, "STUDENT");
    }

    protected RequestPostProcessor instructor() {
        return asStaff(owner);
    }

    // --- Requests

    protected ResultActions send(HttpMethod method, String path, String json, RequestPostProcessor caller)
            throws Exception {
        return mockMvc.perform(request(method, path)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .with(caller));
    }

    protected ResultActions saveLecture(Long id, int second, boolean finished) throws Exception {
        return send(HttpMethod.POST, "/api/v1/learning-lectures", """
                {"lecture_id": %d, "watching_second": %d, "finished": %b}""".formatted(id, second, finished), student());
    }

    protected ResultActions submit(Long quiz, String answers) throws Exception {
        return send(
                HttpMethod.POST,
                "/api/v1/learning-quizzes/%d/attempts".formatted(quiz),
                "{\"answers\": %s}".formatted(answers),
                student());
    }

    protected static String chosen(Long question, List<Long> answers) {
        return """
                {"question_id": %d, "answer_ids": %s}""".formatted(question, answers);
    }

    /** Submits the quiz with every question answered correctly. */
    protected ResultActions passQuiz(Long quiz) throws Exception {
        return submit(
                quiz,
                jdbcTemplate
                        .queryForList("select id from question where quiz_id = ? order by id", Long.class, quiz)
                        .stream()
                        .map(question -> chosen(question, answers(question, true)))
                        .collect(Collectors.joining(",", "[", "]")));
    }

    protected ResultActions learn() throws Exception {
        return mockMvc.perform(get("/api/v1/courses/{slug}/learn", slug).with(student()));
    }

    protected ResultActions myCourses() throws Exception {
        return mockMvc.perform(get("/api/v1/learning-course/student").with(student()));
    }

    protected ResultActions requestCertificate() throws Exception {
        return send(HttpMethod.POST, "/api/v1/certificates", "{\"course_id\": %d}".formatted(courseId), student());
    }

    protected ResultActions joinFreeCourse(String email) throws Exception {
        return mockMvc.perform(post("/api/v1/learning-course")
                .param("courseId", courseId.toString())
                .with(as(email, "STUDENT")));
    }

    protected ResultActions delete(String path, Long id) throws Exception {
        return send(HttpMethod.DELETE, path + "/" + id, "", instructor());
    }

    protected static <T> T read(ResultActions result, String path) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), path);
    }

    // --- Content and saved data

    protected Long addLecture(float number, UUID video, int duration) {
        Lecture lecture = Lecture.builder()
                .title("Lecture " + number)
                .number(number)
                .video(video == null ? null : entityManager.getReference(StoredMedia.class, video))
                .duration(duration)
                .section(entityManager.getReference(Section.class, sectionId))
                .build();
        transaction.executeWithoutResult(_ -> entityManager.persist(lecture));
        return lecture.getId();
    }

    protected Long addQuiz(float number) {
        Quiz quiz = Quiz.builder()
                .title("Quiz " + number)
                .number(number)
                .section(entityManager.getReference(Section.class, sectionId))
                .build();
        transaction.executeWithoutResult(_ -> entityManager.persist(quiz));
        return quiz.getId();
    }

    /** Adds one answer for each value, which says whether it is correct. */
    protected Long addQuestion(Long quiz, QuestionType type, boolean... correct) {
        Question question = Question.builder()
                .title("Question")
                .type(type)
                .quiz(entityManager.getReference(Quiz.class, quiz))
                .build();
        transaction.executeWithoutResult(_ -> {
            entityManager.persist(question);
            for (boolean value : correct) {
                entityManager.persist(Answer.builder()
                        .answerText("Answer")
                        .reason("Reason")
                        .correct(value)
                        .question(question)
                        .build());
            }
        });
        return question.getId();
    }

    protected List<Long> answers(Long question, boolean correct) {
        return jdbcTemplate.queryForList(
                "select id from answer where question_id = ? and correct = ? order by id",
                Long.class,
                question,
                correct);
    }

    protected Long studentId() {
        return findStudent(enrolledStudent).getId();
    }

    /** Skips the watching, for tests about something else. */
    protected void finishLecture(Long id) {
        jdbcTemplate.update("""
                insert into learning_lecture (student_id, lecture_id, access_time, finished, watching_second)
                values (?, ?, ?, true, 0)""", studentId(), id, time);
    }

    protected int count(String table) {
        return jdbcTemplate.queryForObject(
                "select count(*) from %s where student_id = ?".formatted(table), Integer.class, studentId());
    }
}
