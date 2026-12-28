package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.CourseStatus;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.course.model.Quiz;
import com.backend.elearning.course.model.Section;
import com.backend.elearning.discussion.model.QuestionLecture;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.learning.model.LearningLecture;
import com.backend.elearning.learning.model.LearningQuiz;
import com.backend.elearning.learning.model.Note;
import com.backend.elearning.media.model.Video;
import com.backend.elearning.order.model.Cart;
import com.backend.elearning.order.model.EOrderStatus;
import com.backend.elearning.order.model.Order;
import com.backend.elearning.order.model.OrderDetail;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Checks that deleted content is hidden without losing the students' data, and what cannot be deleted. */
class CourseDeletionTest extends CourseApiTest {

    private static final String LECTURES = "/api/v1/admin/lectures/";
    private static final String QUIZZES = "/api/v1/admin/quizzes/";
    private static final String SECTIONS = "/api/v1/admin/sections/";
    private static final String QUESTIONS = "/api/v1/admin/questions/";
    private static final String COURSES = "/api/v1/admin/courses/";
    private static final String NOTES = "/api/v1/notes";
    private static final String DISCUSSIONS = "/api/v1/question-lecture";
    private static final RequestPostProcessor ADMIN = as("admin", "ADMIN");

    private RequestPostProcessor instructor;
    private RequestPostProcessor student;

    /** Not on sale, so that every lecture can be deleted. */
    @BeforeEach
    void stopSelling() {
        instructor = as(owner, "INSTRUCTOR");
        student = as(enrolledStudent, "STUDENT");
        updateCourse(course -> course.setStatus(CourseStatus.UNPUBLISHED));
    }

    @Test
    void usedContentIsHiddenAndTheStudentsDataIsKept() throws Exception {
        LearningLecture progress = save(lectureProgress(lectureId, true));
        Note note = save(note());
        QuestionLecture discussion = save(discussion());
        LearningQuiz quizProgress = save(quizProgress(true));

        expectDeleted(LECTURES + lectureId);
        expectDeleted(QUIZZES + quizId);

        assertThat(entityManager.find(Lecture.class, lectureId).getDeletedAt()).isNotNull();
        assertThat(entityManager.find(Quiz.class, quizId).getDeletedAt()).isNotNull();
        assertThat(entityManager.find(LearningLecture.class, progress.getId())).isNotNull();
        assertThat(entityManager.find(Note.class, note.getId())).isNotNull();
        assertThat(entityManager.find(QuestionLecture.class, discussion.getId()))
                .isNotNull();
        assertThat(entityManager.find(LearningQuiz.class, quizProgress.getId())).isNotNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"lecture", "quiz"})
    void sectionWithAnItemLeftIsKept(String left) throws Exception {
        expectDeleted(left.equals("lecture") ? QUIZZES + quizId : LECTURES + lectureId);

        send(DELETE, SECTIONS + sectionId, "", instructor)
                .andExpect(jsonPath("$.data").value("section_has_items"))
                .andExpect(jsonPath("$.message")
                        .value("Section %d has lectures or quizzes and cannot be deleted".formatted(sectionId)));

        assertThat(entityManager.find(Section.class, sectionId).getDeletedAt()).isNull();
    }

    @Test
    void contentCanBeDeletedStepByStepUntilTheCourseIsGone() throws Exception {
        deleteAll("LearningCourse");

        expectError(send(DELETE, COURSES + courseId, "", instructor), "400", ErrorCode.COURSE_HAS_SECTIONS);
        hideEverything();
        expectDeleted(COURSES + courseId);

        assertThat(entityManager.find(Course.class, courseId)).isNull();
        assertThat(entityManager.find(Section.class, sectionId)).isNull();
        assertThat(entityManager.find(Lecture.class, lectureId)).isNull();
        assertThat(entityManager.find(Quiz.class, quizId)).isNull();
    }

    @Test
    void courseIsDeletedOnlyWhenNobodyHasIt() throws Exception {
        hideEverything();
        Order order = save(Order.builder()
                .student(studentEntity())
                .status(EOrderStatus.PENDING)
                .build());
        save(OrderDetail.builder().order(order).course(course()).price(100L).build());
        save(Cart.builder().student(studentEntity()).course(course()).build());

        expectError(send(DELETE, COURSES + courseId, "", instructor), "400", ErrorCode.COURSE_HAS_STUDENTS);
        deleteAll("LearningCourse");
        expectError(send(DELETE, COURSES + courseId, "", instructor), "400", ErrorCode.COURSE_ALREADY_PURCHASED);
        deleteAll("OrderDetail");
        expectError(send(DELETE, COURSES + courseId, "", instructor), "400", ErrorCode.COURSE_HAS_CARTS);
        deleteAll("Cart");

        expectDeleted(COURSES + courseId);
        assertThat(course()).isNull();
    }

    @Test
    void hiddenContentDisappearsFromEveryScreen() throws Exception {
        Long secondLecture = addLecture(videoId);
        updateCourse(course -> course.setStatus(CourseStatus.PUBLISHED));
        expectDeleted(LECTURES + lectureId);
        expectDeleted(QUIZZES + quizId);

        for (ResultActions screen : courseScreens()) {
            screen.andExpect(jsonPath("$.status").value("200"))
                    .andExpect(jsonPath("$..curriculums.length()").value(1))
                    .andExpect(jsonPath("$..curriculums[0].id").value(secondLecture.intValue()));
        }
        get("/api/v1/courses/" + courseId, student)
                .andExpect(jsonPath("$.data.total_lecture_course").value(1))
                .andExpect(jsonPath("$.data.total_duration_course").value("1 phút 0 giây"));
        get("/api/v1/learning-course/student", student)
                .andExpect(jsonPath("$.data[0].course.total_lectures").value(1))
                .andExpect(jsonPath("$.data[0].course.total_duration_course").value("1 phút 0 giây"));

        updateCourse(course -> course.setStatus(CourseStatus.UNPUBLISHED));
        expectDeleted(LECTURES + secondLecture);
        expectDeleted(SECTIONS + sectionId);
        updateCourse(course -> course.setStatus(CourseStatus.PUBLISHED));

        List<ResultActions> screens = courseScreens();
        for (ResultActions screen : screens.subList(0, 3)) {
            screen.andExpect(jsonPath("$.status").value("200"))
                    .andExpect(jsonPath("$..sections.length()").value(0));
        }
        expectError(screens.getLast(), "400", ErrorCode.SECTION_NOT_FOUND);
    }

    /** The section detail is the last one. */
    private List<ResultActions> courseScreens() throws Exception {
        return List.of(
                get("/api/v1/courses/" + courseId, student),
                get("/api/v1/courses/%s/learn".formatted(slug), student),
                get(COURSES + courseId, instructor),
                get(SECTIONS + sectionId, instructor));
    }

    @Test
    void hiddenContentCannotBeChangedOrUsed() throws Exception {
        hideEverything();
        String before = contentAndStudentData();

        expectRefused(PUT, LECTURES + lectureId, itemBody(), instructor, ErrorCode.LECTURE_NOT_FOUND);
        expectRefused(PUT, QUIZZES + quizId, itemBody(), instructor, ErrorCode.QUIZ_NOT_FOUND);
        expectRefused(PUT, SECTIONS + sectionId, sectionBody(), instructor, ErrorCode.SECTION_NOT_FOUND);
        expectRefused(PUT, QUESTIONS + questionId, questionBody(), instructor, ErrorCode.QUESTION_NOT_FOUND);
        expectRefused(GET, QUESTIONS + questionId, "", instructor, ErrorCode.QUESTION_NOT_FOUND);
        expectRefused(POST, LECTURES, itemBody(), instructor, ErrorCode.SECTION_NOT_FOUND);
        expectRefused(POST, QUIZZES, itemBody(), instructor, ErrorCode.SECTION_NOT_FOUND);
        expectRefused(POST, QUESTIONS, questionBody(), instructor, ErrorCode.QUIZ_NOT_FOUND);
        expectRefused(POST, "/api/v1/learning-lectures", progressBody(), student, ErrorCode.LECTURE_NOT_FOUND);
        expectRefused(
                POST,
                "/api/v1/learning-quizzes/%d/attempts".formatted(quizId),
                "{\"answers\": []}",
                student,
                ErrorCode.QUIZ_NOT_FOUND);
        expectRefused(POST, NOTES, noteBody(null), student, ErrorCode.LECTURE_NOT_FOUND);
        expectRefused(POST, DISCUSSIONS, discussionBody(), student, ErrorCode.LECTURE_NOT_FOUND);

        expectDeleted(LECTURES + lectureId);
        expectRefused(DELETE, QUIZZES + quizId, "", instructor, ErrorCode.QUIZ_NOT_FOUND);
        expectRefused(DELETE, SECTIONS + sectionId, "", instructor, ErrorCode.SECTION_NOT_FOUND);
        assertThat(contentAndStudentData()).isEqualTo(before);
    }

    @Test
    void notesAndDiscussionsOfAHiddenLectureStillWorkById() throws Exception {
        Long noteId = save(note()).getId();
        Long discussionId = save(discussion()).getId();
        List<String> lists = List.of(
                DISCUSSIONS + "/lectures/" + lectureId,
                DISCUSSIONS + "/section/" + sectionId,
                DISCUSSIONS + "/course/" + courseId);
        for (String list : lists) {
            get(list, student).andExpect(jsonPath("$.data.total_elements").value(1));
        }

        expectDeleted(LECTURES + lectureId);

        for (String list : lists) {
            get(list, student)
                    .andExpect(jsonPath("$.status").value("200"))
                    .andExpect(jsonPath("$.data.total_elements").value(0))
                    .andExpect(jsonPath("$.data.content.length()").value(0));
        }
        expectOk(send(PUT, DISCUSSIONS + "/" + discussionId, discussionBody(), student));
        expectOk(send(POST, "/api/v1/student-answer", """
                {"content": "Answer", "question_lecture_id": %d}""".formatted(discussionId), student));
        for (String list : List.of(NOTES + "/section/" + sectionId, NOTES + "/course/" + courseId)) {
            get(list, student)
                    .andExpect(jsonPath("$.data[0].id").value(noteId.intValue()))
                    .andExpect(jsonPath("$.data[0].lecture_id").value(lectureId.intValue()));
        }
        expectOk(send(PUT, NOTES, noteBody(noteId), student));
        send(DELETE, NOTES + "/" + noteId, "", student)
                .andExpect(jsonPath("$.status").value("204"));
        assertThat(entityManager.find(Note.class, noteId)).isNull();
    }

    @Test
    void percentageCountsOnlyVisibleAndFinishedItems() throws Exception {
        Long second = addLecture(videoId);
        Long third = addLecture(videoId);
        save(lectureProgress(lectureId, true));
        save(lectureProgress(second, true));
        save(lectureProgress(third, false));
        LearningQuiz unfinished = save(quizProgress(false));
        expectPercentage(50);

        expectDeleted(LECTURES + lectureId);
        expectPercentage(33);

        transaction.executeWithoutResult(
                _ -> entityManager.find(LearningQuiz.class, unfinished.getId()).setFinished(true));
        expectPercentage(66);

        for (String item : List.of(LECTURES + second, LECTURES + third, QUIZZES + quizId)) {
            expectDeleted(item);
        }
        expectPercentage(0);
    }

    private void expectPercentage(int expected) throws Exception {
        get("/api/v1/learning-course/student", student)
                .andExpect(jsonPath("$.data[0].percent_finished").value(expected));
    }

    @Test
    void courseOnSaleKeepsOneLectureWithAVideo() throws Exception {
        Long withoutVideo = addLecture(null);
        updateCourse(course -> course.setStatus(CourseStatus.PUBLISHED));
        String before = contentAndStudentData();

        for (RequestPostProcessor staff : List.of(instructor, ADMIN)) {
            for (ResultActions refused : List.of(
                    send(DELETE, LECTURES + lectureId, "", staff),
                    send(PUT, LECTURES + lectureId, itemBody(), staff),
                    send(PUT, LECTURES + lectureId, itemBody().replace("}", ", \"video\": \" \"}"), staff))) {
                expectError(refused, "400", ErrorCode.COURSE_NOT_READY);
                refused.andExpect(
                        jsonPath("$.message").value("Course %d is missing: lecture video".formatted(courseId)));
            }
        }
        assertThat(contentAndStudentData()).isEqualTo(before);

        expectOk(send(PUT, LECTURES + withoutVideo, itemBody(), instructor));
        expectDeleted(LECTURES + withoutVideo);
        expectDeleted(QUIZZES + quizId);
        addLecture(videoId);
        expectDeleted(LECTURES + lectureId);
    }

    @Test
    void lastVideoCanBeRemovedAfterTheOwnerStopsSelling() throws Exception {
        updateCourse(course -> course.setStatus(CourseStatus.PUBLISHED));
        send(POST, COURSES + courseId + "/unpublish", "", instructor)
                .andExpect(jsonPath("$.status").value("204"));

        expectOk(send(PUT, LECTURES + lectureId, itemBody(), instructor));
        expectDeleted(LECTURES + lectureId);
        send(POST, COURSES + courseId + "/submit", "", instructor)
                .andExpect(jsonPath("$.data").value("course_not_ready"));
    }

    @Test
    void onlyOneOfTheLastTwoVideosCanBeDeletedAtTheSameTime() throws Exception {
        for (int i = 0; i < 10; i++) {
            Long first = addLecture(videoId);
            Long second = addLecture(videoId);
            updateCourse(course -> course.setStatus(CourseStatus.PUBLISHED));
            if (i == 0) {
                expectDeleted(LECTURES + lectureId);
            }
            Long other = remaining(first, second);
            if (other != null) {
                expectDeleted(LECTURES + other);
            }

            List<String> results = deleteTogether(LECTURES + first, LECTURES + second);

            assertThat(results).containsExactlyInAnyOrder("204", "course_not_ready");
        }
    }

    /** The lecture that the previous round kept. */
    private Long remaining(Long first, Long second) {
        return entityManager
                .createQuery("""
                        select l.id from Lecture l
                        where l.section.id = :section and l.deletedAt is null and l.id not in (:first, :second)""", Long.class)
                .setParameter("section", sectionId)
                .setParameter("first", first)
                .setParameter("second", second)
                .getResultList()
                .stream()
                .findFirst()
                .orElse(null);
    }

    @Test
    void savingProgressOrANoteDuringTheDeleteNeverFailsUnexpectedly() throws Exception {
        for (int i = 0; i < 10; i++) {
            Long lecture = addLecture(videoId);
            String use = i % 2 == 0
                    ? progressBody().replace(lectureId.toString(), lecture.toString())
                    : noteBody(null).replace(lectureId.toString(), lecture.toString());
            try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
                Future<ResultActions> deleted = executor.submit(() -> send(DELETE, LECTURES + lecture, "", instructor));
                Future<ResultActions> saved = executor.submit(() -> send(POST, pathOf(use), use, student));
                assertThat(result(deleted)).isEqualTo("204");
                assertThat(result(saved)).isIn("200", "204", "lecture_not_found");
            }
        }
    }

    private static String pathOf(String body) {
        return body.contains("watching_second") ? "/api/v1/learning-lectures" : NOTES;
    }

    private List<String> deleteTogether(String path, String otherPath) throws Exception {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<ResultActions> one = executor.submit(() -> send(DELETE, path, "", instructor));
            Future<ResultActions> two = executor.submit(() -> send(DELETE, otherPath, "", instructor));
            return List.of(result(one), result(two));
        }
    }

    /** The error code, or the status of a request that succeeded. */
    private static String result(Future<ResultActions> response) throws Exception {
        String body =
                response.get(30, TimeUnit.SECONDS).andReturn().getResponse().getContentAsString();
        String status = JsonPath.read(body, "$.status");
        return status.startsWith("2") ? status : JsonPath.read(body, "$.data");
    }

    private void hideEverything() throws Exception {
        expectDeleted(LECTURES + lectureId);
        expectDeleted(QUIZZES + quizId);
        expectDeleted(SECTIONS + sectionId);
    }

    private void expectDeleted(String path) throws Exception {
        send(DELETE, path, "", instructor).andExpect(jsonPath("$.status").value("204"));
    }

    private void expectRefused(
            HttpMethod method, String path, String body, RequestPostProcessor caller, ErrorCode expected)
            throws Exception {
        expectError(send(method, path, body, caller), "400", expected);
    }

    private static void expectOk(ResultActions result) throws Exception {
        result.andExpect(jsonPath("$.status").value("200"));
    }

    private ResultActions get(String path, RequestPostProcessor caller) throws Exception {
        return send(GET, path, "", caller);
    }

    private ResultActions send(HttpMethod method, String path, String body, RequestPostProcessor caller)
            throws Exception {
        String url = path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
        return mockMvc.perform(request(method, url)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .with(caller));
    }

    /** Fits lectures and quizzes. Without a video. */
    private String itemBody() {
        return """
                {"title": "Changed", "number": 2, "duration": 60, "section_id": %d}""".formatted(sectionId);
    }

    private String sectionBody() {
        return """
                {"title": "Changed", "number": 2, "course_id": %d}""".formatted(courseId);
    }

    private String questionBody() {
        return """
                {"title": "Changed", "type": "SINGLE_CHOICE", "quiz_id": %d, "answers": [
                    {"answer_text": "Changed", "correct": true}]}""".formatted(quizId);
    }

    private String progressBody() {
        return """
                {"lecture_id": %d, "watching_second": 5, "finished": true}""".formatted(lectureId);
    }

    private String noteBody(Long noteId) {
        return """
                {"id": %d, "content": "Changed", "second": 5, "lecture_id": %d}""".formatted(noteId, lectureId);
    }

    private String discussionBody() {
        return """
                {"title": "Changed", "description": "Changed", "lecture_id": %d}""".formatted(lectureId);
    }

    private Long addLecture(UUID video) {
        return save(Lecture.builder()
                        .title("Added lecture")
                        .number(5)
                        .video(video == null ? null : entityManager.getReference(Video.class, video))
                        .duration(60)
                        .section(entityManager.getReference(Section.class, sectionId))
                        .build())
                .getId();
    }

    private LearningLecture lectureProgress(Long id, boolean finished) {
        return LearningLecture.builder()
                .student(studentEntity())
                .lecture(entityManager.getReference(Lecture.class, id))
                .finished(finished)
                .build();
    }

    private LearningQuiz quizProgress(boolean finished) {
        return LearningQuiz.builder()
                .student(studentEntity())
                .quiz(entityManager.getReference(Quiz.class, quizId))
                .finished(finished)
                .build();
    }

    private Note note() {
        return Note.builder()
                .student(studentEntity())
                .lecture(entityManager.getReference(Lecture.class, lectureId))
                .content("Note")
                .build();
    }

    private QuestionLecture discussion() {
        return QuestionLecture.builder()
                .student(studentEntity())
                .lecture(entityManager.getReference(Lecture.class, lectureId))
                .title("Question")
                .build();
    }

    private <T> T save(T entity) {
        transaction.executeWithoutResult(_ -> entityManager.persist(entity));
        return entity;
    }

    private void deleteAll(String entity) {
        transaction.executeWithoutResult(_ -> entityManager
                .createQuery("delete from %s e where e.course.id = :id".formatted(entity))
                .setParameter("id", courseId)
                .executeUpdate());
    }

    private Student studentEntity() {
        return findStudent(enrolledStudent);
    }

    private Course course() {
        return entityManager.find(Course.class, courseId);
    }

    /** Every row, to show that a refused request changed nothing. */
    private String contentAndStudentData() {
        StringBuilder rows = new StringBuilder();
        Stream.concat(
                        CONTENT_TABLES.stream(),
                        Stream.of("learning_lecture", "learning_quiz", "note", "question_lecture"))
                .forEach(table -> rows.append(entityManager
                        .createNativeQuery("select string_agg(t\\:\\:text, '|' order by id) from %s t".formatted(table))
                        .getSingleResult()));
        return rows.toString();
    }
}
