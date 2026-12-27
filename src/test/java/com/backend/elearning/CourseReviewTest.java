package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.CourseStatus;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.User;
import com.backend.elearning.media.model.Video;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Checks how a course is submitted, approved, refused, rechecked and taken off sale. */
class CourseReviewTest extends CourseApiTest {

    private static final String COURSE = "/api/v1/admin/courses/{id}";
    private static final String COURSES = "/api/v1/admin/courses/paging";
    private static final String LECTURE = "/api/v1/admin/lectures/{id}";
    private static final String ADMIN_EMAIL = "review-admin";
    private static final RequestPostProcessor ADMIN = as(ADMIN_EMAIL, "ADMIN");
    private static final LocalDateTime EDITED = LocalDateTime.of(2026, 1, 2, 3, 4, 5, 123_456_000);
    private static final String REASON = "The video has no sound";

    private RequestPostProcessor ownerLogin;

    @BeforeEach
    void completeCourse() {
        ownerLogin = as(owner, "INSTRUCTOR");
        saveAdmin();
        updateCourse(course -> {
            course.setStatus(CourseStatus.UNPUBLISHED);
            course.setImageId("image");
            course.setDescription("Description");
            course.setContentUpdatedAt(EDITED);
        });
    }

    @Test
    void ownerSubmitsAndAdminApproves() throws Exception {
        expectDone(submit(ownerLogin));
        assertThat(course().getStatus()).isEqualTo(CourseStatus.UNDER_REVIEW);

        expectDone(approve(loadedEditTime()));

        assertThat(course().getStatus()).isEqualTo(CourseStatus.PUBLISHED);
        assertThat(course().getReviewedAt()).isNotNull();
        mockMvc.perform(get("/api/v1/courses/search").param("keyword", course().getTitle()))
                .andExpect(jsonPath("$.data.content[*].id", contains(courseId.intValue())));
    }

    @ParameterizedTest
    @CsvSource({
        "UNPUBLISHED, approve",
        "UNPUBLISHED, refuse",
        "UNPUBLISHED, unpublish",
        "UNDER_REVIEW, submit",
        "PUBLISHED, submit",
        "UNPUBLISHED, UNDER_REVIEW",
        "UNDER_REVIEW, UNDER_REVIEW",
        "PUBLISHED, UNDER_REVIEW"
    })
    void otherStepsAreRefused(CourseStatus from, String step) throws Exception {
        updateCourse(course -> course.setStatus(from));

        ResultActions result = switch (step) {
            case "submit" -> submit(ownerLogin);
            case "unpublish" -> unpublish(ownerLogin);
            case "approve" -> approve(EDITED);
            case "refuse" -> refuse(REASON);
            default -> setStatus("{\"status\": \"UNDER_REVIEW\"}", ADMIN);
        };

        expectError(result, "400", ErrorCode.INVALID_COURSE_STATUS);
        assertThat(course())
                .extracting(Course::getStatus, Course::getReasonRefused, Course::getReviewedAt)
                .containsExactly(from, null, null);
    }

    @ParameterizedTest
    @EnumSource(value = CourseStatus.class, names = "UNPUBLISHED", mode = EnumSource.Mode.EXCLUDE)
    void refusingAndStoppingSalesLeadToUnpublished(CourseStatus from) throws Exception {
        updateCourse(course -> course.setStatus(from));
        expectDone(refuse(REASON));
        assertThat(course().getStatus()).isEqualTo(CourseStatus.UNPUBLISHED);
        assertThat(course().getReasonRefused()).isEqualTo(REASON);

        updateCourse(course -> course.setStatus(from));
        expectDone(unpublish(ownerLogin));
        assertThat(course().getStatus()).isEqualTo(CourseStatus.UNPUBLISHED);
        assertThat(course().getReasonRefused()).isEqualTo(REASON);
        assertThat(course().getContentUpdatedAt()).isEqualTo(EDITED);
    }

    @Test
    void submittingNamesEverythingThatIsMissing() throws Exception {
        expectMissing(course -> course.setImageId(" "), "image");
        expectMissing(course -> course.setDescription("\n "), "description");
        expectMissing(course -> course.setPrice(null), "price");
        expectMissing(course -> course.setPrice(0L), "price");
        setVideo(null);
        expectMissing(_ -> {}, "lecture video");
        expectMissing(
                course -> {
                    course.setImageId(null);
                    course.setDescription(null);
                    course.setPrice(-1L);
                },
                "image, description, price, lecture video");

        setVideo(videoId);
        updateCourse(course -> {
            course.setPrice(null);
            course.setFree(true);
        });
        expectDone(submit(ownerLogin));
    }

    private void expectMissing(Consumer<Course> change, String missing) throws Exception {
        updateCourse(change);
        ResultActions result = submit(ownerLogin);
        expectError(result, "400", ErrorCode.COURSE_NOT_READY);
        result.andExpect(jsonPath("$.message").value("Course %d is missing: %s".formatted(courseId, missing)));
        assertThat(course().getStatus()).isEqualTo(CourseStatus.UNPUBLISHED);
        updateCourse(course -> {
            course.setImageId("image");
            course.setDescription("Description");
            course.setPrice(100L);
        });
    }

    @Test
    void statusAndReasonAreValidated() throws Exception {
        updateCourse(course -> course.setStatus(CourseStatus.UNDER_REVIEW));

        for (String body : List.of(
                "{}",
                "{\"status\": \"UNPUBLISHED\"}",
                "{\"status\": \"UNPUBLISHED\", \"reason\": \"  \"}",
                "{\"status\": \"UNPUBLISHED\", \"reason\": \"%s\"}".formatted("a".repeat(256)))) {
            expectError(setStatus(body, ADMIN), "400", ErrorCode.BAD_REQUEST);
        }
        assertThat(course().getStatus()).isEqualTo(CourseStatus.UNDER_REVIEW);
        expectDone(refuse("a".repeat(255)));
    }

    @Test
    void reasonIsKeptForAdminsUntilTheApproval() throws Exception {
        updateCourse(course -> course.setStatus(CourseStatus.UNDER_REVIEW));
        expectDone(refuse(REASON));
        expectDone(submit(ownerLogin));
        load(ADMIN).andExpect(jsonPath("$.data.reason").value(REASON));

        expectDone(approve(EDITED));

        load(ADMIN).andExpect(jsonPath("$.data.reason").value(""));
        assertThat(course().getReasonRefused()).isNull();
    }

    @Test
    void onlyTheRightPeopleChangeTheStatus() throws Exception {
        RequestPostProcessor otherLogin = as(otherInstructor, "INSTRUCTOR");
        expectError(submit(otherLogin), "403", ErrorCode.UNAUTHORIZED);
        expectError(submit(as(enrolledStudent, "STUDENT")), "403", ErrorCode.UNAUTHORIZED);
        expectError(submit(anonymous()), "401", ErrorCode.UNAUTHENTICATED);
        expectDone(submit(ADMIN));

        expectError(unpublish(otherLogin), "403", ErrorCode.UNAUTHORIZED);
        expectError(unpublish(ADMIN), "403", ErrorCode.UNAUTHORIZED);
        expectError(unpublish(anonymous()), "401", ErrorCode.UNAUTHENTICATED);
        String approval = "{\"status\": \"PUBLISHED\", \"content_updated_at\": \"%s\"}".formatted(EDITED);
        expectError(setStatus(approval, ownerLogin), "403", ErrorCode.UNAUTHORIZED);
        expectError(setStatus(approval, anonymous()), "401", ErrorCode.UNAUTHENTICATED);
        assertThat(course().getStatus()).isEqualTo(CourseStatus.UNDER_REVIEW);

        courseId = UNKNOWN_ID;
        expectError(submit(ownerLogin), "400", ErrorCode.COURSE_NOT_FOUND);
        expectError(unpublish(ownerLogin), "400", ErrorCode.COURSE_NOT_FOUND);
        expectError(approve(null), "400", ErrorCode.COURSE_NOT_FOUND);
    }

    @ParameterizedTest
    @EnumSource(value = CourseStatus.class, names = "UNPUBLISHED", mode = EnumSource.Mode.EXCLUDE)
    void adminCannotApproveWhatTheyHaveNotSeen(CourseStatus status) throws Exception {
        updateCourse(course -> course.setStatus(CourseStatus.PUBLISHED));
        LocalDateTime loaded = loadedEditTime();
        expectOk(editLecture());
        updateCourse(course -> course.setStatus(status));

        expectError(approve(loaded), "400", ErrorCode.COURSE_CONTENT_CHANGED);
        expectError(approve(null), "400", ErrorCode.COURSE_CONTENT_CHANGED);
        assertThat(course().getStatus()).isEqualTo(status);
        assertThat(course().getReviewedAt()).isNull();

        expectDone(approve(loadedEditTime()));
        assertThat(course().getReviewedAt()).isNotNull();
    }

    @Test
    void approvalIsRefusedAfterCancelEditAndNewSubmission() throws Exception {
        expectDone(submit(ownerLogin));
        LocalDateTime loaded = loadedEditTime();
        expectDone(unpublish(ownerLogin));
        expectOk(editLecture());
        expectDone(submit(ownerLogin));

        expectError(approve(loaded), "400", ErrorCode.COURSE_CONTENT_CHANGED);
    }

    @Test
    void courseThatWasNeverEditedIsRecheckedWithoutATime() throws Exception {
        updateCourse(course -> {
            course.setStatus(CourseStatus.PUBLISHED);
            course.setContentUpdatedAt(null);
        });
        load(ADMIN)
                .andExpect(jsonPath("$.data.content_updated_at").value(nullValue()))
                .andExpect(jsonPath("$.data.reviewed_at").value(nullValue()));

        expectError(approve(EDITED), "400", ErrorCode.COURSE_CONTENT_CHANGED);
        expectDone(approve(null));
    }

    @Test
    void editedCoursesOnSaleAreListedUntilTheRecheck() throws Exception {
        expectEdited(ADMIN, null, false);
        expectDone(submit(ownerLogin));
        expectEdited(ADMIN, null, false);
        expectDone(approve(EDITED));
        expectEdited(ADMIN, null, false);

        expectOk(editLecture());

        expectEdited(ADMIN, null, true);
        expectEdited(ADMIN, CourseStatus.PUBLISHED, true);
        expectEdited(ADMIN, CourseStatus.UNPUBLISHED, false);
        expectEdited(ownerLogin, null, true);
        expectEdited(as(otherInstructor, "INSTRUCTOR"), null, false);

        expectDone(approve(loadedEditTime()));
        expectEdited(ADMIN, null, false);
        expectOk(editLecture());
        expectDone(refuse(REASON));
        expectEdited(ADMIN, null, false);
    }

    @Test
    void courseOnSaleSinceBeforeTheDeploymentIsListedAfterItsFirstEdit() throws Exception {
        updateCourse(course -> {
            course.setStatus(CourseStatus.PUBLISHED);
            course.setContentUpdatedAt(null);
        });
        expectEdited(ADMIN, null, false);

        expectOk(editLecture());

        expectEdited(ADMIN, null, true);
    }

    /** The paging API and the review read the account and not only the login. */
    private void saveAdmin() {
        transaction.executeWithoutResult(_ -> {
            entityManager
                    .createQuery("delete from User u where u.email = :email")
                    .setParameter("email", ADMIN_EMAIL)
                    .executeUpdate();
            entityManager.persist(User.builder()
                    .email(ADMIN_EMAIL)
                    .active(true)
                    .role(ERole.ROLE_ADMIN)
                    .build());
        });
    }

    private void expectEdited(RequestPostProcessor caller, CourseStatus status, boolean listed) throws Exception {
        var request = get(COURSES)
                .param("editedSinceReview", "true")
                .param("keyword", course().getTitle())
                .with(caller);
        if (status != null) {
            request.param("status", status.name());
        }
        mockMvc.perform(request)
                .andExpect(jsonPath("$.data.total_elements").value(listed ? 1 : 0))
                .andExpect(jsonPath("$.data.content[*].id", is(listed ? List.of(courseId.intValue()) : List.of())));
    }

    /** The second request must wait for the first and then see its result. */
    @Test
    void editDuringATakedownKeepsTheCourseUnpublished() throws Exception {
        for (Request edit : List.<Request>of(this::editCourse, this::editLecture)) {
            updateCourse(course -> course.setStatus(CourseStatus.PUBLISHED));

            expectOk(sendWhileLocked(course -> course.setStatus(CourseStatus.UNPUBLISHED), edit));

            assertThat(course().getStatus()).isEqualTo(CourseStatus.UNPUBLISHED);
        }
    }

    @Test
    void approvalDuringATakedownIsRefused() throws Exception {
        updateCourse(course -> course.setStatus(CourseStatus.PUBLISHED));

        expectError(
                sendWhileLocked(course -> course.setStatus(CourseStatus.UNPUBLISHED), () -> approve(EDITED)),
                "400",
                ErrorCode.INVALID_COURSE_STATUS);
    }

    @Test
    void editThatWaitsForASubmissionIsRefused() throws Exception {
        ResultActions edit = sendWhileLocked(course -> course.setStatus(CourseStatus.UNDER_REVIEW), this::editLecture);

        expectError(edit, "400", ErrorCode.COURSE_UNDER_REVIEW);
        assertThat(course().getContentUpdatedAt()).isEqualTo(EDITED);
    }

    @Test
    void approvingAndRefusingAtTheSameTimeLeavesAMatchingReason() throws Exception {
        for (int i = 0; i < 10; i++) {
            updateCourse(course -> {
                course.setStatus(CourseStatus.UNDER_REVIEW);
                course.setReasonRefused(null);
            });
            try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
                Future<ResultActions> approval = executor.submit(() -> approve(EDITED));
                Future<ResultActions> refusal = executor.submit(() -> refuse(REASON));
                String approved = body(approval.get());
                assertThat(approved).doesNotContain("internal_error");
                expectDone(refusal.get());
            }
            // Refusing also works after the approval, so the course always ends up refused.
            assertThat(course().getStatus()).isEqualTo(CourseStatus.UNPUBLISHED);
            assertThat(course().getReasonRefused()).isEqualTo(REASON);
        }
    }

    private interface Request {
        ResultActions send() throws Exception;
    }

    private ResultActions sendWhileLocked(Consumer<Course> change, Request request) throws Exception {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            return transaction
                    .execute(_ -> {
                        change.accept(entityManager.find(Course.class, courseId));
                        entityManager.flush();
                        Future<ResultActions> sent = executor.submit(request::send);
                        assertThatThrownBy(() -> sent.get(1, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);
                        return sent;
                    })
                    .get();
        }
    }

    private ResultActions submit(RequestPostProcessor caller) throws Exception {
        return mockMvc.perform(post(COURSE + "/submit", courseId).with(caller));
    }

    private ResultActions unpublish(RequestPostProcessor caller) throws Exception {
        return mockMvc.perform(post(COURSE + "/unpublish", courseId).with(caller));
    }

    private ResultActions approve(LocalDateTime editTime) throws Exception {
        String time = editTime == null ? "" : ", \"content_updated_at\": \"%s\"".formatted(editTime);
        return setStatus("{\"status\": \"PUBLISHED\"%s}".formatted(time), ADMIN);
    }

    private ResultActions refuse(String reason) throws Exception {
        return setStatus("{\"status\": \"UNPUBLISHED\", \"reason\": \"%s\"}".formatted(reason), ADMIN);
    }

    private ResultActions setStatus(String body, RequestPostProcessor caller) throws Exception {
        return mockMvc.perform(put(COURSE + "/status", courseId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .with(caller));
    }

    private ResultActions editLecture() throws Exception {
        return mockMvc.perform(put(LECTURE, lectureId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"title": "Changed", "number": 2, "duration": 60, "video": "%s", "section_id": %d}""".formatted(videoId, sectionId))
                .with(ownerLogin));
    }

    private ResultActions editCourse() throws Exception {
        String title = course().getTitle();
        Integer categoryId = course().getCategory().getId();
        return mockMvc.perform(put(COURSE, courseId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"title": "%s", "free": true, "image": "", "category_id": %d}""".formatted(title, categoryId))
                .with(ownerLogin));
    }

    private ResultActions load(RequestPostProcessor caller) throws Exception {
        return mockMvc.perform(get(COURSE, courseId).with(caller));
    }

    private LocalDateTime loadedEditTime() throws Exception {
        return LocalDateTime.parse(JsonPath.<String>read(body(load(ADMIN)), "$.data.content_updated_at"));
    }

    private void setVideo(UUID video) {
        transaction.executeWithoutResult(_ -> entityManager
                .find(Lecture.class, lectureId)
                .setVideo(video == null ? null : entityManager.getReference(Video.class, video)));
    }

    private Course course() {
        return entityManager.find(Course.class, courseId);
    }

    private static String body(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }

    private static void expectDone(ResultActions result) throws Exception {
        result.andExpect(jsonPath("$.status").value("204"));
    }

    private static void expectOk(ResultActions result) throws Exception {
        result.andExpect(jsonPath("$.status").value("200"));
    }
}
