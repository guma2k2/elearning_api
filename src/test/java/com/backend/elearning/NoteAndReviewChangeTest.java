package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.CourseStatus;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.learning.model.Note;
import com.backend.elearning.review.model.Review;
import com.backend.elearning.review.model.ReviewStatus;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Checks who can edit notes, and who can write, edit and resubmit reviews. */
class NoteAndReviewChangeTest extends CourseApiTest {

    private static final String NOTES = "/api/v1/notes";
    private static final String REVIEWS = "/api/v1/reviews";
    private static final String REVIEW = "/api/v1/reviews/{id}";
    private static final String PUBLIC_REVIEWS = "/api/v1/reviews/search/{courseId}";
    private static final String REVIEW_LIST = "/api/v1/admin/reviews/paging";
    private static final String REVIEW_STATUS = "/api/v1/admin/reviews/{id}/status";

    @Test
    void enrolledStudentCanWriteAndEdit_whenTheCourseIsNotPublished() throws Exception {
        updateCourse(course -> course.setStatus(CourseStatus.UNPUBLISHED));
        Long noteId = saveNote(enrolledStudent);
        Long reviewId = saveReview(enrolledStudent);
        RequestPostProcessor student = as(enrolledStudent, "STUDENT");

        send(put(NOTES), noteBody(noteId, lectureId), student)
                .andExpect(jsonPath("$.data.content").value("Changed"));
        send(put(REVIEW, reviewId), reviewBody(courseId), student)
                .andExpect(jsonPath("$.data.content").value("Changed"));
        send(put(REVIEW_STATUS, reviewId), statusBody(ReviewStatus.UNDER_REVIEW), student)
                .andExpect(jsonPath("$.status").value("204"));
        send(post(REVIEWS), reviewBody(courseId), student)
                .andExpect(jsonPath("$.data.status").value("UNDER_REVIEW"));

        assertThat(reviews(enrolledStudent)).containsExactly("Changed 1 UNDER_REVIEW", "Changed 1 UNDER_REVIEW");
    }

    @Test
    void studentEnrolledTwiceCanWriteAndEdit() throws Exception {
        transaction.executeWithoutResult(_ -> enroll(enrolledStudent));
        RequestPostProcessor student = as(enrolledStudent, "STUDENT");

        send(put(NOTES), noteBody(saveNote(enrolledStudent), lectureId), student)
                .andExpect(jsonPath("$.status").value("200"));
        send(post(REVIEWS), reviewBody(courseId), student)
                .andExpect(jsonPath("$.status").value("200"));
    }

    @Test
    void studentWithoutEnrollmentChangesNothing() throws Exception {
        // This student is enrolled in the first course only, and all changes are to the second one.
        String student = enrolledStudent;
        Long ownCourse = courseId;
        Long ownLecture = lectureId;
        createCourse();
        Long noteId = saveNote(student);
        Long reviewId = saveReview(student);

        for (ResultActions refused : List.of(
                send(put(NOTES), noteBody(noteId, ownLecture), as(student, "STUDENT")),
                send(post(REVIEWS), reviewBody(courseId), as(student, "STUDENT")),
                send(put(REVIEW, reviewId), reviewBody(ownCourse), as(student, "STUDENT")),
                send(put(REVIEW_STATUS, reviewId), statusBody(ReviewStatus.UNDER_REVIEW), as(student, "STUDENT")))) {
            expectError(refused, "403", ErrorCode.COURSE_NOT_ENROLLED);
        }

        assertThat(noteContent(noteId)).isEqualTo("Before");
        assertThat(reviews(student)).containsExactly("Before 5 UNPUBLISHED");
    }

    @Test
    void anotherEnrolledStudentCannotChangeThem() throws Exception {
        transaction.executeWithoutResult(_ -> enroll(otherStudent));
        Long noteId = saveNote(enrolledStudent);
        Long reviewId = saveReview(enrolledStudent);
        RequestPostProcessor other = as(otherStudent, "STUDENT");

        for (ResultActions refused : List.of(
                send(put(NOTES), noteBody(noteId, lectureId), other),
                send(put(REVIEW, reviewId), reviewBody(courseId), other),
                send(put(REVIEW_STATUS, reviewId), statusBody(ReviewStatus.UNDER_REVIEW), other))) {
            expectError(refused, "403", ErrorCode.UNAUTHORIZED);
        }

        assertThat(noteContent(noteId)).isEqualTo("Before");
        assertThat(reviews(enrolledStudent)).containsExactly("Before 5 UNPUBLISHED");
    }

    @Test
    void staffCannotReview_evenWithTheEmailOfAnEnrolledStudent() throws Exception {
        for (RequestPostProcessor staff : List.of(as(enrolledStudent, "INSTRUCTOR"), as(owner, "INSTRUCTOR"))) {
            expectError(send(post(REVIEWS), reviewBody(courseId), staff), "403", ErrorCode.UNAUTHORIZED);
        }

        assertThat(reviews(enrolledStudent)).isEmpty();
    }

    @Test
    void adminCanSetAnyReviewStatus() throws Exception {
        Long reviewId = saveReview(otherStudent);

        for (ReviewStatus status : ReviewStatus.values()) {
            send(put(REVIEW_STATUS, reviewId), statusBody(status), as("admin", "ADMIN"))
                    .andExpect(jsonPath("$.status").value("204"));
            assertThat(reviews(otherStudent)).containsExactly("Before 5 " + status);
        }
    }

    @Test
    void adminCanListReviewsToApprove() throws Exception {
        // Also covers a course without a level, which a new course does not have yet.
        updateCourse(course -> course.setLevel(null));
        Long reviewId = saveReview(enrolledStudent);
        transaction.executeWithoutResult(
                _ -> entityManager.find(Review.class, reviewId).setContent("By " + enrolledStudent));

        mockMvc.perform(get(REVIEW_LIST).with(as("admin", "ADMIN")))
                .andExpect(jsonPath("$.status").value("200"));
        mockMvc.perform(get(REVIEW_LIST)
                        .param("keyword", enrolledStudent)
                        .param("status", "UNPUBLISHED")
                        .with(as("admin", "ADMIN")))
                .andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath("$.data..rating_star").value(contains(5)))
                .andExpect(jsonPath("$.data..student.email").value(contains(enrolledStudent)))
                .andExpect(jsonPath("$.data..course.id").value(contains(courseId.intValue())))
                .andExpect(jsonPath("$.data..course.level").value(contains("")));
        mockMvc.perform(get(REVIEW_LIST)
                        .param("keyword", enrolledStudent)
                        .param("status", "PUBLISHED")
                        .with(as("admin", "ADMIN")))
                .andExpect(jsonPath("$.data..rating_star").isEmpty());
    }

    @Test
    void reviewIsAcceptedOnceTheEnrollmentIsSaved() throws Exception {
        RequestPostProcessor student = as(otherStudent, "STUDENT");

        expectError(
                sendDuringEnrollment(otherStudent, () -> send(post(REVIEWS), reviewBody(courseId), student)),
                "403",
                ErrorCode.COURSE_NOT_ENROLLED);
        assertThat(reviews(otherStudent)).isEmpty();

        send(post(REVIEWS), reviewBody(courseId), student)
                .andExpect(jsonPath("$.status").value("200"));
    }

    @Test
    void editedReviewWaitsForApprovalAgain_onlyWhenItWasApproved() throws Exception {
        RequestPostProcessor student = as(enrolledStudent, "STUDENT");
        Long reviewId = saveReview(enrolledStudent);
        send(put(REVIEW, reviewId), reviewBody(courseId), student)
                .andExpect(jsonPath("$.data.status").value("UNPUBLISHED"));

        approve(reviewId);
        expectPublicReviews(null, 1);
        send(put(REVIEW, reviewId), reviewBody(courseId), student)
                .andExpect(jsonPath("$.data.status").value("UNDER_REVIEW"));

        assertThat(reviews(enrolledStudent)).containsExactly("Changed 1 UNDER_REVIEW");
        expectPublicReviews(null);
        mockMvc.perform(get("/api/v1/courses/{id}", courseId))
                .andExpect(jsonPath("$.data.rating_count").value(0));
        approve(reviewId);
        expectPublicReviews(null, 1);
        mockMvc.perform(get("/api/v1/courses/{id}", courseId))
                .andExpect(jsonPath("$.data.average_rating").value(1.0));
    }

    @Test
    void ratingMustBeFromOneToFive() throws Exception {
        RequestPostProcessor student = as(enrolledStudent, "STUDENT");
        Long reviewId = saveReview(enrolledStudent);

        for (int stars : List.of(0, 6, -1)) {
            expectError(send(post(REVIEWS), reviewBody(courseId, stars), student), "400", ErrorCode.BAD_REQUEST);
            expectError(
                    send(put(REVIEW, reviewId), reviewBody(courseId, stars), student), "400", ErrorCode.BAD_REQUEST);
        }
        assertThat(reviews(enrolledStudent)).containsExactly("Before 5 UNPUBLISHED");
        for (int stars : List.of(1, 5)) {
            send(put(REVIEW, reviewId), reviewBody(courseId, stars), student)
                    .andExpect(jsonPath("$.data.rating_star").value(stars));
        }
    }

    @Test
    void publicReviewsAreApprovedOnesWithoutEmailAndReason() throws Exception {
        Long approved = saveReview(enrolledStudent);
        send(put(REVIEW_STATUS, approved), """
                {"status": "UNPUBLISHED", "reason": "Rude"}""", as("admin", "ADMIN"));
        approve(approved);
        Long waiting = saveReview(otherStudent);
        transaction.executeWithoutResult(
                _ -> entityManager.find(Review.class, waiting).setRatingStar(4));

        expectPublicReviews(null, 5);
        expectPublicReviews("5", 5);
        expectPublicReviews("4");
        for (RequestPostProcessor caller : List.of(anonymous(), as(enrolledStudent, "STUDENT"), as("admin", "ADMIN"))) {
            for (MockHttpServletRequestBuilder request : List.of(
                    get(PUBLIC_REVIEWS, courseId), get(PUBLIC_REVIEWS, courseId).param("ratingStar", "5"))) {
                mockMvc.perform(request.with(caller))
                        .andExpect(jsonPath("$.data.percent_five_star").value(100))
                        .andExpect(jsonPath("$.data.percent_four_star").value(0))
                        .andExpect(jsonPath("$.data.content[0].reason").value(""))
                        .andExpect(jsonPath("$.data.content[0].student.email").doesNotExist())
                        .andExpect(jsonPath("$.data.content[0].student.id")
                                .value(findStudent(enrolledStudent).getId().intValue()))
                        .andExpect(
                                jsonPath("$.data.content[0].student.first_name").hasJsonPath())
                        .andExpect(jsonPath("$.data.content[0].student.photo").hasJsonPath())
                        .andExpect(jsonPath("$.data.content[0].student.role").value("ROLE_STUDENT"))
                        .andExpect(jsonPath("$.data.content[0].created_at").isNotEmpty());
            }
        }
    }

    @Test
    void myCoursesShowsTheNewestOwnReview_evenBeforeItIsApproved() throws Exception {
        approve(saveReview(enrolledStudent));
        Long newest = saveReview(enrolledStudent);
        send(put(REVIEW_STATUS, newest), """
                {"status": "UNPUBLISHED", "reason": "Rude"}""", as("admin", "ADMIN"));

        mockMvc.perform(get("/api/v1/learning-course/student").with(as(enrolledStudent, "STUDENT")))
                .andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath("$.data[0].review.id").value(newest.intValue()))
                .andExpect(jsonPath("$.data[0].review.status").value("UNPUBLISHED"))
                .andExpect(jsonPath("$.data[0].review.reason").value("Rude"))
                .andExpect(jsonPath("$.data[0].course.rating_count").value(1));
    }

    @Test
    void unknownIdsAndAnonymousCallersAreRefused() throws Exception {
        RequestPostProcessor student = as(enrolledStudent, "STUDENT");
        expectError(send(post(REVIEWS), reviewBody(UNKNOWN_ID), student), "400", ErrorCode.COURSE_NOT_FOUND);
        expectError(send(put(REVIEW, UNKNOWN_ID), reviewBody(courseId), student), "400", ErrorCode.REVIEW_NOT_FOUND);

        for (ResultActions refused : List.of(
                send(put(NOTES), noteBody(UNKNOWN_ID, lectureId), anonymous()),
                send(post(REVIEWS), reviewBody(courseId), anonymous()),
                send(put(REVIEW, UNKNOWN_ID), reviewBody(courseId), anonymous()),
                send(put(REVIEW_STATUS, UNKNOWN_ID), statusBody(ReviewStatus.UNDER_REVIEW), anonymous()))) {
            expectError(refused, "401", ErrorCode.UNAUTHENTICATED);
        }
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String body, RequestPostProcessor caller)
            throws Exception {
        return mockMvc.perform(
                request.contentType(MediaType.APPLICATION_JSON).content(body).with(caller));
    }

    private static String noteBody(Long noteId, Long lectureId) {
        return """
                {"id": %d, "lecture_id": %d, "content": "Changed", "second": 5}""".formatted(noteId, lectureId);
    }

    private static String reviewBody(Long courseId) {
        return reviewBody(courseId, 1);
    }

    private static String reviewBody(Long courseId, int stars) {
        return """
                {"course_id": %d, "content": "Changed", "rating_star": %d}""".formatted(courseId, stars);
    }

    private void approve(Long reviewId) throws Exception {
        send(put(REVIEW_STATUS, reviewId), statusBody(ReviewStatus.PUBLISHED), as("admin", "ADMIN"))
                .andExpect(jsonPath("$.status").value("204"));
    }

    private void expectPublicReviews(String ratingStar, Integer... stars) throws Exception {
        MockHttpServletRequestBuilder request = get(PUBLIC_REVIEWS, courseId);
        if (ratingStar != null) {
            request.param("ratingStar", ratingStar);
        }
        mockMvc.perform(request)
                .andExpect(jsonPath("$.data.total_elements").value(stars.length))
                .andExpect(jsonPath("$.data.content[*].rating_star").value(is(List.of(stars))));
    }

    private static String statusBody(ReviewStatus status) {
        return """
                {"status": "%s"}""".formatted(status);
    }

    private Long saveNote(String student) {
        return transaction.execute(_ -> {
            Note note = Note.builder()
                    .student(findStudent(student))
                    .lecture(entityManager.getReference(Lecture.class, lectureId))
                    .content("Before")
                    .build();
            entityManager.persist(note);
            return note.getId();
        });
    }

    private Long saveReview(String student) {
        return transaction.execute(_ -> {
            Review review = Review.builder()
                    .student(findStudent(student))
                    .course(entityManager.getReference(Course.class, courseId))
                    .content("Before")
                    .ratingStar(5)
                    .status(ReviewStatus.UNPUBLISHED)
                    .build();
            entityManager.persist(review);
            return review.getId();
        });
    }

    private String noteContent(Long noteId) {
        return entityManager.find(Note.class, noteId).getContent();
    }

    private List<String> reviews(String student) {
        return entityManager
                .createQuery("select r from Review r where r.student.email = :email order by r.id", Review.class)
                .setParameter("email", student)
                .getResultList()
                .stream()
                .map(review -> review.getContent() + " " + review.getRatingStar() + " " + review.getStatus())
                .toList();
    }
}
