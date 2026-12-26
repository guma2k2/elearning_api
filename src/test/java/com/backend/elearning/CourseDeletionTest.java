package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.course.model.Quiz;
import com.backend.elearning.course.model.Section;
import com.backend.elearning.discussion.model.QuestionLecture;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.learning.model.LearningLecture;
import com.backend.elearning.learning.model.LearningQuiz;
import com.backend.elearning.learning.model.Note;
import com.backend.elearning.order.model.Cart;
import com.backend.elearning.order.model.EOrderStatus;
import com.backend.elearning.order.model.Order;
import com.backend.elearning.order.model.OrderDetail;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.ResultActions;

/** Checks that content which students have used cannot be deleted. */
class CourseDeletionTest extends CourseApiTest {

    private static final String LECTURES = "/api/v1/admin/lectures/{id}";
    private static final String QUIZZES = "/api/v1/admin/quizzes/{id}";
    private static final String COURSES = "/api/v1/admin/courses/{id}";

    private Long emptyQuizId;

    @BeforeEach
    void addQuizWithoutQuestions() {
        emptyQuizId = transaction.execute(_ -> {
            Quiz quiz = Quiz.builder()
                    .title("Empty quiz")
                    .number(2)
                    .section(entityManager.getReference(Section.class, sectionId))
                    .build();
            entityManager.persist(quiz);
            return quiz.getId();
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"progress", "note", "question"})
    void usedLectureCannotBeDeleted(String use) throws Exception {
        save(lectureUse(use));

        expectError(send(LECTURES, lectureId), "400", ErrorCode.LECTURE_IN_USE);

        assertThat(entityManager.find(Lecture.class, lectureId)).isNotNull();
        assertThat(course().getContentUpdatedAt()).isNull();
    }

    @Test
    void usedQuizCannotBeDeleted() throws Exception {
        save(quizUse());

        expectError(send(QUIZZES, emptyQuizId), "400", ErrorCode.QUIZ_IN_USE);

        assertThat(entityManager.find(Quiz.class, emptyQuizId)).isNotNull();
        assertThat(course().getContentUpdatedAt()).isNull();
    }

    @Test
    void unusedContentCanBeDeletedAndAQuizWithQuestionsCannot() throws Exception {
        expectError(send(QUIZZES, quizId), "400", ErrorCode.BAD_REQUEST);

        send(QUIZZES, emptyQuizId).andExpect(jsonPath("$.status").value("204"));
        send(LECTURES, lectureId).andExpect(jsonPath("$.status").value("204"));

        assertThat(entityManager.find(Quiz.class, emptyQuizId)).isNull();
        assertThat(entityManager.find(Lecture.class, lectureId)).isNull();
    }

    @Test
    void courseIsDeletedOnlyWhenNobodyHasIt() throws Exception {
        expectError(send(COURSES, courseId), "400", ErrorCode.COURSE_HAS_SECTIONS);
        updateCourse(course -> course.getSections().clear());
        Order order =
                Order.builder().student(student()).status(EOrderStatus.PENDING).build();
        save(order);
        save(OrderDetail.builder().order(order).course(course()).price(100L).build());
        save(Cart.builder().student(student()).course(course()).build());

        expectError(send(COURSES, courseId), "400", ErrorCode.COURSE_HAS_STUDENTS);
        deleteAll("LearningCourse");
        expectError(send(COURSES, courseId), "400", ErrorCode.COURSE_ALREADY_PURCHASED);
        deleteAll("OrderDetail");
        expectError(send(COURSES, courseId), "400", ErrorCode.COURSE_HAS_CARTS);
        deleteAll("Cart");

        send(COURSES, courseId).andExpect(jsonPath("$.status").value("204"));
        assertThat(course()).isNull();
    }

    /** The check finds nothing, because the student's record is not committed yet. */
    @Test
    void contentUsedDuringTheDeleteIsKept() throws Exception {
        expectError(deleteWhileSaving(lectureUse("progress"), LECTURES, lectureId), "400", ErrorCode.LECTURE_IN_USE);
        expectError(deleteWhileSaving(quizUse(), QUIZZES, emptyQuizId), "400", ErrorCode.QUIZ_IN_USE);

        assertThat(entityManager.find(Lecture.class, lectureId)).isNotNull();
        assertThat(entityManager.find(Quiz.class, emptyQuizId)).isNotNull();
    }

    private ResultActions deleteWhileSaving(Object studentRecord, String path, Long id) throws Exception {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            return transaction
                    .execute(_ -> {
                        entityManager.persist(studentRecord);
                        entityManager.flush();
                        Future<ResultActions> response = executor.submit(() -> send(path, id));
                        assertThatThrownBy(() -> response.get(1, TimeUnit.SECONDS))
                                .isInstanceOf(TimeoutException.class);
                        return response;
                    })
                    .get();
        }
    }

    private ResultActions send(String path, Long id) throws Exception {
        return mockMvc.perform(delete(path, id).with(as(owner, "INSTRUCTOR")));
    }

    private Object lectureUse(String use) {
        Lecture lecture = entityManager.find(Lecture.class, lectureId);
        return switch (use) {
            case "progress" ->
                LearningLecture.builder().student(student()).lecture(lecture).build();
            case "note" ->
                Note.builder()
                        .student(student())
                        .lecture(lecture)
                        .content("Note")
                        .build();
            default ->
                QuestionLecture.builder()
                        .student(student())
                        .lecture(lecture)
                        .title("Question")
                        .build();
        };
    }

    private LearningQuiz quizUse() {
        return LearningQuiz.builder()
                .student(student())
                .quiz(entityManager.find(Quiz.class, emptyQuizId))
                .build();
    }

    private void save(Object studentRecord) {
        transaction.executeWithoutResult(_ -> entityManager.persist(studentRecord));
    }

    private void deleteAll(String entity) {
        transaction.executeWithoutResult(_ -> entityManager
                .createQuery("delete from %s e where e.course.id = :id".formatted(entity))
                .setParameter("id", courseId)
                .executeUpdate());
    }

    private Student student() {
        return findStudent(enrolledStudent);
    }

    private Course course() {
        return entityManager.find(Course.class, courseId);
    }
}
