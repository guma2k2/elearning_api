package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.review.model.Review;
import com.backend.elearning.review.model.ReviewStatus;
import com.jayway.jsonpath.JsonPath;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** One review per student and course, its content, its moderation and its lists (spec 016, part C). */
class StudentReviewTest extends CourseApiTest {

    private static final String REVIEWS = "/api/v1/reviews";
    private static final String REVIEW = "/api/v1/reviews/{id}";
    private static final String PUBLIC_REVIEWS = "/api/v1/reviews/search/{courseId}";
    private static final String REVIEW_LIST = "/api/v1/admin/reviews/paging";
    private static final String REVIEW_STATUS = "/api/v1/admin/reviews/{id}/status";
    private static final RequestPostProcessor ADMIN = as("admin", "ADMIN");
    private static final int REVIEW_COUNT = 5;

    private RequestPostProcessor student;

    @BeforeEach
    void logIn() {
        student = as(enrolledStudent, "STUDENT");
    }

    // --- One review per course

    @ParameterizedTest
    @EnumSource(ReviewStatus.class)
    void aSecondReviewIsRefused(ReviewStatus status) throws Exception {
        Long reviewId = saveReview(enrolledStudent, courseId, 5, status);

        ResultActions second = create("Second");

        expectError(second, "400", ErrorCode.REVIEW_ALREADY_EXISTS);
        second.andExpect(jsonPath("$.message").value("You have already reviewed course " + courseId));
        assertThat(countReviews()).isEqualTo(1);
        assertThat(review(reviewId))
                .extracting(Review::getContent, Review::getRatingStar, Review::getStatus)
                .containsExactly("Before", 5, status);
    }

    @Test
    void otherCoursesAndOtherStudentsAreNotAffected() throws Exception {
        expectOk(create("First"));
        transaction.executeWithoutResult(_ -> enroll(otherStudent));
        expectOk(send(post(REVIEWS), createBody("Other student"), as(otherStudent, "STUDENT")));

        String firstStudent = enrolledStudent;
        createCourse();
        transaction.executeWithoutResult(_ -> enroll(firstStudent));
        expectOk(create("Other course"));
    }

    @RepeatedTest(3)
    void onlyOneOfTwoRequestsAtOnceIsSaved() throws Exception {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<ResultActions> first = executor.submit(() -> create("Same time"));
            Future<ResultActions> second = executor.submit(() -> create("Same time"));

            assertThat(List.of(statusOf(first.get()), statusOf(second.get()))).containsExactlyInAnyOrder("200", "400");
        }
        assertThat(countReviews()).isEqualTo(1);
    }

    @Test
    void aReviewThatIsBeingSavedAlsoCounts() throws Exception {
        ResultActions second = sendWhileLocked(
                () -> saveReview(enrolledStudent, courseId, 5, ReviewStatus.UNDER_REVIEW), () -> create("Second"));

        expectError(second, "400", ErrorCode.REVIEW_ALREADY_EXISTS);
        assertThat(countReviews()).isEqualTo(1);
    }

    // --- Content

    @Test
    void contentIsValidated() throws Exception {
        List<String> invalid = List.of("null", "\"\"", "\"  \\n \"", "\"" + "a".repeat(2001) + "\"");
        for (String content : invalid) {
            expectError(send(post(REVIEWS), body(content, courseId), student), "400", ErrorCode.BAD_REQUEST);
        }
        assertThat(countReviews()).isZero();

        expectOk(create("a".repeat(2000)));
        Long reviewId = onlyReviewId();
        assertThat(review(reviewId).getContent()).hasSize(2000);
        for (String content : invalid) {
            expectError(send(put(REVIEW, reviewId), body(content, courseId), student), "400", ErrorCode.BAD_REQUEST);
        }
        assertThat(review(reviewId).getContent()).hasSize(2000);
        expectOk(edit(reviewId, "b".repeat(2000)));
        assertThat(review(reviewId).getContent()).isEqualTo("b".repeat(2000));
    }

    @Test
    void theCourseIsRequiredOnlyWhenCreating() throws Exception {
        String withoutCourse = """
                {"content": "Changed", "rating_star": 4}""";
        expectError(send(post(REVIEWS), withoutCourse, student), "400", ErrorCode.BAD_REQUEST);

        Long reviewId = saveReview(enrolledStudent, courseId, 5, ReviewStatus.UNDER_REVIEW);
        expectOk(send(put(REVIEW, reviewId), withoutCourse, student));
        // Still ignored, as before.
        expectOk(send(put(REVIEW, reviewId), body("\"Changed\"", UNKNOWN_ID), student));

        assertThat(review(reviewId).getContent()).isEqualTo("Changed");
        assertThat(review(reviewId).getCourse().getId()).isEqualTo(courseId);
    }

    // --- Moderation

    @Test
    void statusAndReasonAreValidated() throws Exception {
        Long reviewId = saveReview(enrolledStudent, courseId, 5, ReviewStatus.PUBLISHED);

        for (String invalid : List.of(
                "{}",
                "{\"status\": \"UNPUBLISHED\"}",
                statusBody(ReviewStatus.UNPUBLISHED, "  "),
                statusBody(ReviewStatus.UNPUBLISHED, "a".repeat(256)))) {
            expectError(send(put(REVIEW_STATUS, reviewId), invalid, ADMIN), "400", ErrorCode.BAD_REQUEST);
        }
        assertThat(review(reviewId))
                .extracting(Review::getStatus, Review::getReasonRefused)
                .containsExactly(ReviewStatus.PUBLISHED, null);

        setStatus(reviewId, ReviewStatus.UNPUBLISHED, "a".repeat(255), ADMIN);
        assertThat(review(reviewId).getReasonRefused()).hasSize(255);
    }

    @Test
    void theReasonIsTheOneOfTheLastRefusal_untilTheApproval() throws Exception {
        Long reviewId = saveReview(enrolledStudent, courseId, 5, ReviewStatus.UNDER_REVIEW);
        expectReason(reviewId, "");

        setStatus(reviewId, ReviewStatus.UNPUBLISHED, "Rude", ADMIN);
        setStatus(reviewId, ReviewStatus.UNPUBLISHED, "Spam", ADMIN);
        expectReason(reviewId, "Spam");

        expectOk(edit(reviewId, "Better"));
        // A reason only belongs to a refusal.
        setStatus(reviewId, ReviewStatus.UNDER_REVIEW, "Ignored", student);
        expectReason(reviewId, "Spam");

        setStatus(reviewId, ReviewStatus.PUBLISHED, "Ignored", ADMIN);
        expectReason(reviewId, "");
    }

    /** Each request waits for the other change and then keeps it. */
    @Test
    void anEditAndAnApprovalAtTheSameTimeKeepBothChanges() throws Exception {
        Long reviewId = saveReview(enrolledStudent, courseId, 5, ReviewStatus.UNDER_REVIEW);

        ResultActions approval = sendWhileLocked(
                () -> review(reviewId).setContent("New content"),
                () -> send(put(REVIEW_STATUS, reviewId), statusBody(ReviewStatus.PUBLISHED, ""), ADMIN));
        approval.andExpect(jsonPath("$.status").value("204"));
        assertThat(review(reviewId))
                .extracting(Review::getContent, Review::getStatus)
                .containsExactly("New content", ReviewStatus.PUBLISHED);

        ResultActions edit = sendWhileLocked(
                () -> review(reviewId).setStatus(ReviewStatus.UNPUBLISHED), () -> edit(reviewId, "Newer content"));
        expectOk(edit);
        assertThat(review(reviewId))
                .extracting(Review::getContent, Review::getStatus)
                .containsExactly("Newer content", ReviewStatus.UNPUBLISHED);
    }

    // --- Lists

    @Test
    void theModerationListStartsWithTheLastUpdatedReview() throws Exception {
        List<Integer> ids = saveReviewsOfTheSameTime(ReviewStatus.UNDER_REVIEW);
        Collections.reverse(ids);
        assertThat(allPages(() -> get(REVIEW_LIST).param("keyword", slug).with(ADMIN)))
                .isEqualTo(ids);

        Integer oldest = ids.getLast();
        setStatus(oldest.longValue(), ReviewStatus.PUBLISHED, "", ADMIN);

        ids.removeLast();
        ids.addFirst(oldest);
        assertThat(allPages(() -> get(REVIEW_LIST).param("keyword", slug).with(ADMIN)))
                .isEqualTo(ids);
    }

    @Test
    void thePublicListHasAFixedOrderInBothDirections() throws Exception {
        List<Integer> ids = saveReviewsOfTheSameTime(ReviewStatus.PUBLISHED);

        assertThat(allPages(() -> get(PUBLIC_REVIEWS, courseId).param("sortDir", "asc")))
                .isEqualTo(ids);
        assertThat(allPages(() ->
                        get(PUBLIC_REVIEWS, courseId).param("sortDir", "asc").param("ratingStar", "5")))
                .isEqualTo(ids);
        Collections.reverse(ids);
        assertThat(allPages(() -> get(PUBLIC_REVIEWS, courseId))).isEqualTo(ids);
    }

    @ParameterizedTest
    @ValueSource(strings = {"?pageSize=0", "?pageSize=51", "?pageNum=-1", "?pageNum=abc"})
    void invalidPagesAreRefused(String query) throws Exception {
        expectError(mockMvc.perform(get(REVIEW_LIST + query).with(ADMIN)), "400", ErrorCode.BAD_REQUEST);
    }

    @Test
    void theLargestPageAndTheDefaultWork() throws Exception {
        mockMvc.perform(get(REVIEW_LIST).param("pageSize", "50").with(ADMIN))
                .andExpect(jsonPath("$.data.page_size").value(50));
        mockMvc.perform(get(REVIEW_LIST).with(ADMIN))
                .andExpect(jsonPath("$.data.page_number").value(0))
                .andExpect(jsonPath("$.data.page_size").value(20));
    }

    /** Returns the ids in the order of creation. */
    private List<Integer> saveReviewsOfTheSameTime(ReviewStatus status) {
        List<Integer> ids = new ArrayList<>();
        for (int i = 0; i < REVIEW_COUNT; i++) {
            ids.add(saveReview(newStudent(), courseId, 5, status).intValue());
        }
        transaction.executeWithoutResult(_ -> entityManager
                .createNativeQuery("""
                        update review set content = :content, created_at = '2026-01-02 03:04:05',
                            updated_at = '2026-01-02 03:04:05'
                        where course_id = :course""")
                .setParameter("content", "About " + slug)
                .setParameter("course", courseId)
                .executeUpdate());
        return ids;
    }

    private List<Integer> allPages(Callable<MockHttpServletRequestBuilder> request) throws Exception {
        List<Integer> ids = new ArrayList<>();
        for (int page = 0; page < 3; page++) {
            ResultActions result = mockMvc.perform(
                    request.call().param("pageNum", String.valueOf(page)).param("pageSize", "2"));
            result.andExpect(jsonPath("$.data.total_elements").value(REVIEW_COUNT));
            ids.addAll(JsonPath.<List<Integer>>read(json(result), "$.data.content[*].id"));
        }
        return ids;
    }

    private void expectReason(Long reviewId, String reason) throws Exception {
        mockMvc.perform(get("/api/v1/learning-course/student").with(student))
                .andExpect(jsonPath("$.data[0].review.id").value(reviewId.intValue()))
                .andExpect(jsonPath("$.data[0].review.reason").value(reason));
        String list =
                json(mockMvc.perform(get(REVIEW_LIST).param("pageSize", "50").with(ADMIN)));
        assertThat(JsonPath.<List<String>>read(list, "$.data.content[?(@.id == %d)].reason".formatted(reviewId)))
                .containsExactly(reason);
    }

    private ResultActions create(String content) throws Exception {
        return send(post(REVIEWS), createBody(content), student);
    }

    private ResultActions edit(Long reviewId, String content) throws Exception {
        return send(put(REVIEW, reviewId), createBody(content), student);
    }

    private void setStatus(Long reviewId, ReviewStatus status, String reason, RequestPostProcessor caller)
            throws Exception {
        send(put(REVIEW_STATUS, reviewId), statusBody(status, reason), caller)
                .andExpect(jsonPath("$.status").value("204"));
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String body, RequestPostProcessor caller)
            throws Exception {
        return mockMvc.perform(
                request.contentType(MediaType.APPLICATION_JSON).content(body).with(caller));
    }

    private String createBody(String content) {
        return body("\"" + content + "\"", courseId);
    }

    private static String body(String jsonContent, Long courseId) {
        return """
                {"course_id": %d, "content": %s, "rating_star": 4}""".formatted(courseId, jsonContent);
    }

    private static String statusBody(ReviewStatus status, String reason) {
        return """
                {"status": "%s", "reason": "%s"}""".formatted(status, reason);
    }

    private Review review(Long reviewId) {
        return entityManager.find(Review.class, reviewId);
    }

    private Long onlyReviewId() {
        return reviewIds().getFirst();
    }

    private int countReviews() {
        return reviewIds().size();
    }

    private List<Long> reviewIds() {
        return entityManager
                .createQuery("select r.id from Review r where r.student.email = :email", Long.class)
                .setParameter("email", enrolledStudent)
                .getResultList();
    }

    private static void expectOk(ResultActions result) throws Exception {
        result.andExpect(jsonPath("$.status").value("200"));
    }

    private static String statusOf(ResultActions result) throws Exception {
        return JsonPath.read(json(result), "$.status");
    }

    private static String json(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }
}
