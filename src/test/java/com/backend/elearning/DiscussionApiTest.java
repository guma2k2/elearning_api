package com.backend.elearning;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.discussion.model.QuestionLecture;
import com.backend.elearning.discussion.model.StudentAnswer;
import com.backend.elearning.discussion.model.UserAnswer;
import com.backend.elearning.identity.model.User;
import java.util.List;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Shared steps for the questions and answers of a lecture. */
abstract class DiscussionApiTest extends CourseApiTest {

    protected static final String QUESTIONS = "/api/v1/question-lecture";
    protected static final String STUDENT_ANSWERS = "/api/v1/student-answer";
    protected static final String STAFF_ANSWERS = "/api/v1/user-answer";

    protected List<String> lists() {
        return List.of(
                QUESTIONS + "/lectures/" + lectureId,
                QUESTIONS + "/section/" + sectionId,
                QUESTIONS + "/course/" + courseId);
    }

    protected ResultActions read(String path, RequestPostProcessor caller) throws Exception {
        return send(HttpMethod.GET, path, "", caller);
    }

    protected ResultActions send(HttpMethod method, String path, String body, RequestPostProcessor caller)
            throws Exception {
        return mockMvc.perform(request(method, path)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .with(caller));
    }

    protected static void expectStatus(String status, ResultActions result) throws Exception {
        result.andExpect(jsonPath("$.status").value(status));
    }

    protected void expectUnauthorized(ResultActions result) throws Exception {
        expectError(result, "403", ErrorCode.UNAUTHORIZED);
    }

    protected static RequestPostProcessor admin() {
        return as("admin", "ADMIN");
    }

    protected static String questionBody(Long lectureId) {
        return """
                {"title": "Changed", "description": "Changed", "lecture_id": %d}""".formatted(lectureId);
    }

    protected static String answerBody(Long questionLectureId) {
        return """
                {"content": "Changed", "question_lecture_id": %d}""".formatted(questionLectureId);
    }

    protected Long saveQuestion(String student) {
        return save(QuestionLecture.builder()
                        .title("Before")
                        .student(findStudent(student))
                        .lecture(entityManager.getReference(Lecture.class, lectureId))
                        .build())
                .getId();
    }

    protected Long saveStudentAnswer(Long question, String student) {
        return save(StudentAnswer.builder()
                        .content("Before")
                        .student(findStudent(student))
                        .questionLecture(entityManager.getReference(QuestionLecture.class, question))
                        .build())
                .getId();
    }

    protected Long saveStaffAnswer(Long question, String instructor) {
        return save(UserAnswer.builder()
                        .content("Before")
                        .user(entityManager
                                .createQuery("select u from User u where u.email = :email", User.class)
                                .setParameter("email", instructor)
                                .getSingleResult())
                        .questionLecture(entityManager.getReference(QuestionLecture.class, question))
                        .build())
                .getId();
    }

    protected <T> T save(T entity) {
        transaction.executeWithoutResult(_ -> entityManager.persist(entity));
        return entity;
    }

    /** The titles and contents of everything in this course's discussion: questions first, then answers. */
    protected List<String> discussion() {
        Course course = entityManager.getReference(Course.class, courseId);
        return List.of(
                        "select q.title from QuestionLecture q where q.lecture.section.course = :course order by q.title",
                        "select a.content from StudentAnswer a where a.questionLecture.lecture.section.course = :course order by a.content",
                        "select a.content from UserAnswer a where a.questionLecture.lecture.section.course = :course order by a.content")
                .stream()
                .flatMap(query ->
                        entityManager
                                .createQuery(query, String.class)
                                .setParameter("course", course)
                                .getResultList()
                                .stream())
                .toList();
    }
}
