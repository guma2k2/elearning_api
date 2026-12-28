package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.course.model.Section;
import com.backend.elearning.discussion.model.QuestionLecture;
import com.backend.elearning.discussion.model.StudentAnswer;
import com.backend.elearning.discussion.model.UserAnswer;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.User;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.json.JsonMapper;

/** Checks the content, pages and order of the questions and answers of a lecture (spec 016, part D). */
class LectureDiscussionTest extends DiscussionApiTest {

    private static final LocalDateTime JUNE_12 = LocalDateTime.of(2026, 6, 12, 8, 0);
    private static final LocalDateTime JULY_1 = LocalDateTime.of(2026, 7, 1, 8, 0);
    private static final int MAX_TITLE = 255;
    private static final int MAX_TEXT = 5000;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // --- Emails

    @Test
    void noResponseHasAnEmail() throws Exception {
        transaction.executeWithoutResult(_ -> {
            findStudent(enrolledStudent).setFirstName("An");
            findStudent(enrolledStudent).setPhoto("an.png");
        });
        RequestPostProcessor student = as(enrolledStudent, "STUDENT");
        RequestPostProcessor instructor = as(owner, "INSTRUCTOR");
        Long question = saveQuestion(enrolledStudent);
        Long studentAnswer = saveStudentAnswer(question, enrolledStudent);
        Long staffAnswer = saveStaffAnswer(question, owner);

        List<ResultActions> posts = List.of(
                send(HttpMethod.POST, QUESTIONS, questionBody(lectureId), student),
                send(HttpMethod.PUT, QUESTIONS + "/" + question, questionBody(lectureId), student),
                send(HttpMethod.POST, STUDENT_ANSWERS, answerBody(question), student),
                send(HttpMethod.PUT, STUDENT_ANSWERS + "/" + studentAnswer, answerBody(question), student),
                send(HttpMethod.POST, STAFF_ANSWERS, answerBody(question), instructor),
                send(HttpMethod.PUT, STAFF_ANSWERS + "/" + staffAnswer, answerBody(question), instructor));
        List<ResultActions> responses = new ArrayList<>(posts);
        for (RequestPostProcessor caller : List.of(student, instructor, admin())) {
            for (String list : lists()) {
                responses.add(read(list, caller));
            }
            responses.add(read(QUESTIONS + "/" + question, caller));
        }

        for (ResultActions response : responses) {
            response.andExpect(jsonPath("$.status").value("200"));
            assertThat(body(response)).doesNotContain("email", enrolledStudent, owner);
        }
        Integer studentId = findStudent(enrolledStudent).getId().intValue();
        for (int i = 0; i < 2; i++) {
            expectAuthor(posts.get(i), "$.data.student", studentId, "An", "an.png", "ROLE_STUDENT");
            expectAuthor(posts.get(i + 2), "$.data.user", studentId, "An", "an.png", "ROLE_STUDENT");
            posts.get(i + 4)
                    .andExpect(jsonPath("$.data.user.first_name").value("In"))
                    .andExpect(jsonPath("$.data.user.last_name").value("Structor"))
                    .andExpect(jsonPath("$.data.user.role").value("ROLE_INSTRUCTOR"));
        }
        expectAuthor(responses.getLast(), "$.data.student", studentId, "An", "an.png", "ROLE_STUDENT");
        expectAuthor(responses.getLast(), "$.data.answers[0].user", studentId, "An", "an.png", "ROLE_STUDENT");
    }

    // --- Content

    @Test
    void invalidQuestionsAreRefused() throws Exception {
        RequestPostProcessor student = as(enrolledStudent, "STUDENT");
        Long question = saveQuestion(enrolledStudent);
        List<Map<String, Object>> invalid = List.of(
                Map.of("lecture_id", lectureId),
                Map.of("title", "", "lecture_id", lectureId),
                Map.of("title", "   ", "lecture_id", lectureId),
                Map.of("title", "a".repeat(MAX_TITLE + 1), "lecture_id", lectureId),
                Map.of("title", "Changed", "description", "a".repeat(MAX_TEXT + 1), "lecture_id", lectureId));

        for (Map<String, Object> body : invalid) {
            expectBadRequest(send(HttpMethod.POST, QUESTIONS, json(body), student));
            expectBadRequest(send(HttpMethod.PUT, QUESTIONS + "/" + question, json(body), student));
        }
        expectBadRequest(send(HttpMethod.POST, QUESTIONS, json(Map.of("title", "Changed")), student));

        assertThat(discussion()).containsExactly("Before");
    }

    @Test
    void invalidAnswersAreRefused() throws Exception {
        Long question = saveQuestion(enrolledStudent);
        Map<String, Long> answers = Map.of(
                STUDENT_ANSWERS, saveStudentAnswer(question, enrolledStudent),
                STAFF_ANSWERS, saveStaffAnswer(question, owner));
        List<Map<String, Object>> invalid = List.of(
                Map.of("question_lecture_id", question),
                Map.of("content", "", "question_lecture_id", question),
                Map.of("content", "   ", "question_lecture_id", question),
                Map.of("content", "a".repeat(MAX_TEXT + 1), "question_lecture_id", question));

        for (String path : answers.keySet()) {
            RequestPostProcessor author = authorOf(path);
            for (Map<String, Object> body : invalid) {
                expectBadRequest(send(HttpMethod.POST, path, json(body), author));
                expectBadRequest(send(HttpMethod.PUT, path + "/" + answers.get(path), json(body), author));
            }
            expectBadRequest(send(HttpMethod.POST, path, json(Map.of("content", "Changed")), author));
        }

        assertThat(discussion()).containsExactly("Before", "Before", "Before");
    }

    @Test
    void theLongestContentIsSavedExactlyAsEntered() throws Exception {
        String title = padded(" <b>Title</b>", MAX_TITLE);
        String text = padded(" <script>alert('x')</script>\n\t\"code\" ", MAX_TEXT);
        Long question = saveQuestion(enrolledStudent);
        Map<String, Long> answers = Map.of(
                STUDENT_ANSWERS, saveStudentAnswer(question, enrolledStudent),
                STAFF_ANSWERS, saveStaffAnswer(question, owner));
        String questionJson = json(Map.of("title", title, "description", text, "lecture_id", lectureId));

        for (ResultActions response : List.of(
                send(HttpMethod.POST, QUESTIONS, questionJson, as(enrolledStudent, "STUDENT")),
                send(HttpMethod.PUT, QUESTIONS + "/" + question, questionJson, as(enrolledStudent, "STUDENT")))) {
            response.andExpect(jsonPath("$.data.title").value(title))
                    .andExpect(jsonPath("$.data.description").value(text));
        }
        String answerJson = json(Map.of("content", text, "question_lecture_id", question));
        for (String path : answers.keySet()) {
            expectStatus("200", send(HttpMethod.POST, path, answerJson, authorOf(path)));
            expectStatus("200", send(HttpMethod.PUT, path + "/" + answers.get(path), answerJson, authorOf(path)));
        }

        String saved = body(read(QUESTIONS + "/" + question, admin()));
        assertThat(JsonPath.<String>read(saved, "$.data.description")).isEqualTo(text);
        assertThat(JsonPath.<List<String>>read(saved, "$.data.answers[*].content"))
                .hasSize(4)
                .containsOnly(text);
    }

    @Test
    void aQuestionNeedsNoDescription() throws Exception {
        send(
                        HttpMethod.POST,
                        QUESTIONS,
                        json(Map.of("title", "Short", "lecture_id", lectureId)),
                        as(enrolledStudent, "STUDENT"))
                .andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath("$.data.title").value("Short"));
    }

    @Test
    void editingNeedsNoLectureOrQuestion() throws Exception {
        Long question = saveQuestion(enrolledStudent);
        Map<String, Long> answers = Map.of(
                STUDENT_ANSWERS, saveStudentAnswer(question, enrolledStudent),
                STAFF_ANSWERS, saveStaffAnswer(question, owner));

        expectStatus(
                "200",
                send(
                        HttpMethod.PUT,
                        QUESTIONS + "/" + question,
                        json(Map.of("title", "Changed")),
                        as(enrolledStudent, "STUDENT")));
        for (String path : answers.keySet()) {
            expectStatus(
                    "200",
                    send(
                            HttpMethod.PUT,
                            path + "/" + answers.get(path),
                            json(Map.of("content", "Changed")),
                            authorOf(path)));
        }

        assertThat(discussion()).containsExactly("Changed", "Changed", "Changed");
    }

    // --- Pages and order

    @Test
    void theNewestQuestionsComeFirstOnEveryPage() throws Exception {
        Long june = questionAt(JUNE_12);
        Long july = questionAt(JULY_1);
        Long julyWithHigherId = questionAt(JULY_1);
        Long may = questionAt(LocalDateTime.of(2026, 5, 31, 8, 0));
        Long newest = questionAt(LocalDateTime.of(2026, 8, 2, 8, 0));
        saveQuestionOfAHiddenLecture();
        List<Integer> expected = List.of(
                newest.intValue(), julyWithHigherId.intValue(), july.intValue(), june.intValue(), may.intValue());

        for (String list : lists()) {
            List<Integer> ids = new ArrayList<>();
            for (int page = 0; page < 3; page++) {
                String response = body(read(list + "?pageNum=" + page + "&pageSize=2", admin()));
                assertThat(JsonPath.<Integer>read(response, "$.data.page_number"))
                        .isEqualTo(page);
                assertThat(JsonPath.<Integer>read(response, "$.data.total_elements"))
                        .isEqualTo(5);
                assertThat(JsonPath.<Integer>read(response, "$.data.total_pages"))
                        .isEqualTo(3);
                ids.addAll(JsonPath.<List<Integer>>read(response, "$.data.content[*].id"));
            }
            assertThat(ids).isEqualTo(expected);
            read(list, admin())
                    .andExpect(jsonPath("$.data.page_number").value(0))
                    .andExpect(jsonPath("$.data.page_size").value(20));
            expectStatus("200", read(list + "?pageSize=50", admin()));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"?pageSize=0", "?pageSize=51", "?pageNum=-1", "?pageNum=abc"})
    void invalidPagesAreRefused(String query) throws Exception {
        for (String list : lists()) {
            expectBadRequest(read(list + query, admin()));
        }
    }

    @Test
    void unknownIdsReturnAnEmptyPage() throws Exception {
        for (String list : List.of("/lectures/", "/section/", "/course/")) {
            read(QUESTIONS + list + UNKNOWN_ID, as(enrolledStudent, "STUDENT"))
                    .andExpect(jsonPath("$.status").value("200"))
                    .andExpect(jsonPath("$.data.total_elements").value(0))
                    .andExpect(jsonPath("$.data.content.length()").value(0));
        }
    }

    @Test
    void theOldestAnswersComeFirst() throws Exception {
        Long question = saveQuestion(enrolledStudent);
        LocalDateTime june20 = LocalDateTime.of(2026, 6, 20, 8, 0);
        // The staff answers are saved first, so their ids don't follow the times.
        staffAnswerAt(question, "7. January", LocalDateTime.of(2027, 1, 2, 8, 0));
        studentAnswerAt(question, "6. December", LocalDateTime.of(2026, 12, 31, 8, 0));
        staffAnswerAt(question, "4. July", JULY_1);
        staffAnswerAt(question, "2. June, staff", june20.minusDays(1));
        staffAnswerAt(question, "3b. Same time, staff", june20);
        studentAnswerAt(question, "5. July, later", JULY_1.plusSeconds(1));
        studentAnswerAt(question, "1. June", JUNE_12);
        studentAnswerAt(question, "3a. Same time, student", june20);

        List<String> expected = List.of(
                "1. June",
                "2. June, staff",
                "3a. Same time, student",
                "3b. Same time, staff",
                "4. July",
                "5. July, later",
                "6. December",
                "7. January");
        assertThat(JsonPath.<List<String>>read(
                        body(read(QUESTIONS + "/" + question, admin())), "$.data.answers[*].content"))
                .isEqualTo(expected);
        for (String list : lists()) {
            assertThat(JsonPath.<List<String>>read(body(read(list, admin())), "$.data.content[0].answers[*].content"))
                    .isEqualTo(expected);
        }
    }

    /** Both pages are full, so both also count the rows. */
    @Test
    void aLongerPageNeedsNoMoreQueries() throws Exception {
        transaction.executeWithoutResult(_ -> {
            for (int i = 0; i < 21; i++) {
                persistQuestionWithAnswers(entityManager.getReference(Lecture.class, lectureId));
            }
            // Newer, so the list of the course starts with questions from different lectures and sections.
            for (int i = 0; i < 21; i++) {
                persistQuestionWithAnswers(persistLectureInNewSection(null));
            }
        });

        for (String list : lists()) {
            List<Long> counts = countStatements(List.of(
                    get(list).param("pageSize", "1").with(admin()),
                    get(list).param("pageSize", "20").with(admin())));

            assertThat(counts.getLast()).as(list).isEqualTo(counts.getFirst());
        }
    }

    // --- Concurrent requests

    @ParameterizedTest
    @ValueSource(strings = {STUDENT_ANSWERS, STAFF_ANSWERS})
    void aQuestionIsKeptWhenItGetsAnAnswerFirst(String answers) throws Exception {
        Long question = saveQuestion(enrolledStudent);

        ResultActions deletion = sendWhileLocked(
                () -> {
                    QuestionLecture locked = lock(question);
                    entityManager.persist(
                            answers.equals(STUDENT_ANSWERS)
                                    ? StudentAnswer.builder()
                                            .content("First")
                                            .student(findStudent(enrolledStudent))
                                            .questionLecture(locked)
                                            .build()
                                    : UserAnswer.builder()
                                            .content("First")
                                            .user(entityManager
                                                    .find(Course.class, courseId)
                                                    .getUser())
                                            .questionLecture(locked)
                                            .build());
                },
                () -> delete(question));

        expectError(deletion, "400", ErrorCode.QUESTION_ALREADY_ANSWERED);
        assertThat(discussion()).containsExactly("Before", "First");
    }

    @ParameterizedTest
    @ValueSource(strings = {STUDENT_ANSWERS, STAFF_ANSWERS})
    void anAnswerIsRefusedWhenTheQuestionIsDeletedFirst(String answers) throws Exception {
        Long question = saveQuestion(enrolledStudent);

        ResultActions answer = sendWhileLocked(
                () -> entityManager.remove(lock(question)),
                () -> send(HttpMethod.POST, answers, answerBody(question), authorOf(answers)));

        expectError(answer, "400", ErrorCode.QUESTION_LECTURE_NOT_FOUND);
        assertThat(discussion()).isEmpty();
    }

    @RepeatedTest(5)
    void oneOfAnswerAndDeletionWins() throws Exception {
        Long question = saveQuestion(enrolledStudent);

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<ResultActions> answer = executor.submit(
                    () -> send(HttpMethod.POST, STUDENT_ANSWERS, answerBody(question), as(enrolledStudent, "STUDENT")));
            Future<ResultActions> deletion = executor.submit(() -> delete(question));

            if (discussionIsEmptyAfter(answer, deletion)) {
                expectStatus("204", deletion.get());
                expectError(answer.get(), "400", ErrorCode.QUESTION_LECTURE_NOT_FOUND);
            } else {
                expectStatus("200", answer.get());
                expectError(deletion.get(), "400", ErrorCode.QUESTION_ALREADY_ANSWERED);
                assertThat(discussion()).containsExactly("Before", "Changed");
            }
        }
    }

    /** Every request in this class runs without Redis. */
    @Test
    void postsAreNotLimitedWithoutRedis() throws Exception {
        for (int i = 0; i < 11; i++) {
            expectStatus(
                    "200", send(HttpMethod.POST, QUESTIONS, questionBody(lectureId), as(enrolledStudent, "STUDENT")));
        }
    }

    private boolean discussionIsEmptyAfter(Future<?>... requests) throws Exception {
        for (Future<?> request : requests) {
            request.get();
        }
        return discussion().isEmpty();
    }

    private QuestionLecture lock(Long question) {
        return entityManager.find(QuestionLecture.class, question, LockModeType.PESSIMISTIC_WRITE);
    }

    private ResultActions delete(Long question) throws Exception {
        return send(HttpMethod.DELETE, QUESTIONS + "/" + question, "", as(enrolledStudent, "STUDENT"));
    }

    private RequestPostProcessor authorOf(String answers) {
        return answers.equals(STUDENT_ANSWERS) ? as(enrolledStudent, "STUDENT") : as(owner, "INSTRUCTOR");
    }

    private Long questionAt(LocalDateTime time) {
        Long id = saveQuestion(enrolledStudent);
        jdbcTemplate.update("update question_lecture set created_at = ? where id = ?", time, id);
        return id;
    }

    private void studentAnswerAt(Long question, String content, LocalDateTime time) {
        Long id = saveStudentAnswer(question, enrolledStudent);
        jdbcTemplate.update("update student_answer set content = ?, created_at = ? where id = ?", content, time, id);
    }

    private void staffAnswerAt(Long question, String content, LocalDateTime time) {
        Long id = saveStaffAnswer(question, owner);
        jdbcTemplate.update("update user_answer set content = ?, created_at = ? where id = ?", content, time, id);
    }

    private void saveQuestionOfAHiddenLecture() {
        transaction.executeWithoutResult(_ -> entityManager.persist(QuestionLecture.builder()
                .title("Hidden")
                .student(findStudent(enrolledStudent))
                .lecture(persistLectureInNewSection(Instant.now()))
                .build()));
    }

    private Lecture persistLectureInNewSection(Instant deletedAt) {
        Section section = Section.builder()
                .title("Next")
                .number(2)
                .course(entityManager.getReference(Course.class, courseId))
                .build();
        entityManager.persist(section);
        Lecture lecture = Lecture.builder()
                .title("Next lecture")
                .number(2.1f)
                .section(section)
                .deletedAt(deletedAt)
                .build();
        entityManager.persist(lecture);
        return lecture;
    }

    /** Five answers by five people that no other question has. */
    private void persistQuestionWithAnswers(Lecture lecture) {
        QuestionLecture question = QuestionLecture.builder()
                .title("Many")
                .student(persistStudent())
                .lecture(lecture)
                .build();
        entityManager.persist(question);
        for (int i = 0; i < 3; i++) {
            entityManager.persist(StudentAnswer.builder()
                    .content("Answer")
                    .student(persistStudent())
                    .questionLecture(question)
                    .build());
        }
        for (int i = 0; i < 2; i++) {
            User user = User.builder()
                    .email(UUID.randomUUID().toString())
                    .role(ERole.ROLE_ADMIN)
                    .build();
            entityManager.persist(user);
            entityManager.persist(UserAnswer.builder()
                    .content("Answer")
                    .user(user)
                    .questionLecture(question)
                    .build());
        }
    }

    private Student persistStudent() {
        Student student = Student.builder()
                .email(UUID.randomUUID().toString())
                .password("")
                .build();
        entityManager.persist(student);
        return student;
    }

    private void expectBadRequest(ResultActions result) throws Exception {
        expectError(result, "400", ErrorCode.BAD_REQUEST);
    }

    private static void expectAuthor(
            ResultActions result, String path, Integer id, String firstName, String photo, String role)
            throws Exception {
        result.andExpect(jsonPath(path + ".id").value(id))
                .andExpect(jsonPath(path + ".first_name").value(firstName))
                .andExpect(jsonPath(path + ".last_name").hasJsonPath())
                .andExpect(jsonPath(path + ".photo").value(photo))
                .andExpect(jsonPath(path + ".role").value(role));
    }

    private static String padded(String text, int length) {
        return text + "a".repeat(length - text.length() - 1) + " ";
    }

    private static String json(Map<String, Object> body) {
        return JsonMapper.shared().writeValueAsString(body);
    }

    private static String body(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }
}
