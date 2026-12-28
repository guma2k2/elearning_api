package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.CourseStatus;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.User;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Issuing, verifying and revoking certificates (spec 014, part D). */
class CertificateTest extends LearningApiTest {

    private static final String CERTIFICATES = "/api/v1/certificates";

    @BeforeEach
    void nameTheStudent() {
        rename("Nguyen", "Van A");
    }

    private void rename(String firstName, String lastName) {
        jdbcTemplate.update(
                "update student set first_name = ?, last_name = ? where id = ?", firstName, lastName, studentId());
    }

    private void finishCourse() throws Exception {
        finishLecture(lectureId);
        passQuiz(quizId).andExpect(jsonPath("$.data.finished").value(true));
    }

    private String issued() throws Exception {
        finishCourse();
        return read(requestCertificate().andExpect(jsonPath("$.status").value("200")), "$.data.code");
    }

    private ResultActions verify(String code) throws Exception {
        return mockMvc.perform(get(CERTIFICATES + "/{code}", code).with(anonymous()));
    }

    private void expectStatus(String status, String code) throws Exception {
        myCourses()
                .andExpect(jsonPath("$.data[0].certificate_status").value(status))
                .andExpect(jsonPath("$.data[0].certificate_code").value(code));
    }

    @Test
    void aFinishedCourseGivesOneCertificate() throws Exception {
        expectStatus("IN_PROGRESS", null);
        finishCourse();
        expectStatus("READY", null);

        String code = read(requestCertificate(), "$.data.code");

        assertThat(code).matches("[A-Z0-9]{16}");
        passSeconds(60);
        requestCertificate().andExpect(jsonPath("$.data.code").value(code));
        assertThat(count("certificate")).isEqualTo(1);
        expectStatus("ISSUED", code);
        // Exactly these fields, so no email, id or reason for revoking.
        assertThat(CertificateTest.<Map<String, Object>>read(verify(code), "$.data"))
                .isEqualTo(Map.of(
                        "code",
                        code,
                        "student_name",
                        "Nguyen Van A",
                        "course_title",
                        "Course " + slug.substring("Course-".length()),
                        "instructor_name",
                        "In Structor",
                        "issued_at",
                        "2027-01-10T12:00:00Z",
                        "revoked",
                        false));
    }

    @Test
    void eachRefusalHasItsCodeInTheGivenOrder() throws Exception {
        rename(null, "Van A");
        String enrolled = enrolledStudent;
        enrolledStudent = otherStudent;
        expectError(requestCertificate(), "403", ErrorCode.COURSE_NOT_ENROLLED);
        enrolledStudent = enrolled;

        jdbcTemplate.update("update answer set correct = false where question_id = ?", questionId);
        expectError(requestCertificate(), "400", ErrorCode.CERTIFICATE_NOT_AVAILABLE);
        expectStatus("NOT_AVAILABLE", null);

        jdbcTemplate.update("update answer set correct = true where question_id = ?", questionId);
        expectError(requestCertificate(), "400", ErrorCode.CERTIFICATE_NOT_READY);
        requestCertificate()
                .andExpect(jsonPath("$.message")
                        .value("You still have 2 items to finish in course %d".formatted(courseId)));

        finishCourse();
        expectError(requestCertificate(), "400", ErrorCode.STUDENT_NAME_REQUIRED);
        rename("Nguyen", " ");
        expectError(requestCertificate(), "400", ErrorCode.STUDENT_NAME_REQUIRED);
        assertThat(count("certificate")).isZero();
        expectError(send(HttpMethod.POST, CERTIFICATES, "{}", student()), "400", ErrorCode.BAD_REQUEST);
    }

    @ParameterizedTest
    @ValueSource(strings = {"free", "unpublished"})
    void freeCoursesAndCoursesNoLongerOnSaleGiveCertificates(String kind) throws Exception {
        updateCourse(course -> {
            course.setFree(kind.equals("free"));
            course.setStatus(kind.equals("free") ? CourseStatus.PUBLISHED : CourseStatus.UNPUBLISHED);
        });

        assertThat(issued()).hasSize(16);
    }

    @Test
    void laterChangesToTheContentDoNotAffectIt() throws Exception {
        finishCourse();
        Long added = addLecture(5, null, 0);
        expectStatus("IN_PROGRESS", null);
        delete(LECTURES, added);
        expectStatus("READY", null);
        String code = read(requestCertificate(), "$.data.code");

        addLecture(6, null, 0);
        expectStatus("ISSUED", code);
        delete(QUIZZES, quizId);
        expectStatus("ISSUED", code);

        requestCertificate().andExpect(jsonPath("$.data.code").value(code));
        verify(code).andExpect(jsonPath("$.data.revoked").value(false));
    }

    @Test
    void laterNamesDoNotChangeIt() throws Exception {
        String code = issued();
        String before = verify(code).andReturn().getResponse().getContentAsString();

        rename("New", "Name");
        jdbcTemplate.update("update course set title = 'New ' || id where id = ?", courseId);
        jdbcTemplate.update("update \"user\" set first_name = 'New' where email = ?", owner);

        assertThat(verify(code).andReturn().getResponse().getContentAsString()).isEqualTo(before);
    }

    @Test
    void myCertificatesAreNewestFirstAndIncludeRevokedOnes() throws Exception {
        String first = issued();
        String learner = enrolledStudent;
        createCourse();
        enrolledStudent = learner;
        transaction.executeWithoutResult(_ -> enroll(learner));
        passSeconds(60);
        String second = issued();
        revoke(first, "Cheating", createAdmin()).andExpect(jsonPath("$.status").value("204"));

        mockMvc.perform(get(CERTIFICATES).with(student()))
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].code").value(second))
                .andExpect(jsonPath("$.data[0].revoked").value(false))
                .andExpect(jsonPath("$.data[1].code").value(first))
                .andExpect(jsonPath("$.data[1].revoked").value(true));
        mockMvc.perform(get(CERTIFICATES).with(as(otherStudent, "STUDENT")))
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    private RequestPostProcessor createAdmin() {
        String email = "admin-" + slug;
        transaction.executeWithoutResult(_ -> entityManager.persist(
                User.builder().email(email).active(true).role(ERole.ROLE_ADMIN).build()));
        return as(email, "ADMIN");
    }

    private ResultActions revoke(String code, String reason, RequestPostProcessor caller) throws Exception {
        return send(
                HttpMethod.PUT, "/api/v1/admin/certificates/%s/revoke".formatted(code), """
                {"reason": "%s"}""".formatted(reason), caller);
    }

    @Test
    void aRevokedCertificateStaysRevokedWithTheFirstDetails() throws Exception {
        String code = issued();
        RequestPostProcessor admin = createAdmin();
        passSeconds(60);
        revoke(code, "Cheating", admin).andExpect(jsonPath("$.status").value("204"));
        Map<String, Object> first = revocation(code);
        passSeconds(60);
        revoke(code, "Another reason", admin).andExpect(jsonPath("$.status").value("204"));

        assertThat(revocation(code))
                .isEqualTo(first)
                .containsEntry("revoked_reason", "Cheating")
                .containsEntry("revoked_at", "2027-01-10 12:01:00+00")
                .containsEntry(
                        "revoked_by",
                        jdbcTemplate.queryForObject(
                                "select id from \"user\" where email = ?", Long.class, "admin-" + slug));
        verify(code).andExpect(jsonPath("$.data.revoked").value(true));
        expectError(requestCertificate(), "400", ErrorCode.CERTIFICATE_REVOKED);
        expectStatus("REVOKED", null);
    }

    private Map<String, Object> revocation(String code) {
        return jdbcTemplate.queryForMap(
                "select revoked_at::text, revoked_by, revoked_reason from certificate where code = ?", code);
    }

    @Test
    void invalidRevocationsAreRefused() throws Exception {
        String code = issued();

        for (String reason : List.of("", "  ", "a".repeat(256))) {
            expectError(revoke(code, reason, ADMIN), "400", ErrorCode.BAD_REQUEST);
        }
        expectError(revoke("UNKNOWN", "Cheating", ADMIN), "400", ErrorCode.CERTIFICATE_NOT_FOUND);
        expectError(verify("UNKNOWN"), "400", ErrorCode.CERTIFICATE_NOT_FOUND);
        verify(code).andExpect(jsonPath("$.data.revoked").value(false));
    }

    @Test
    void onlyStudentsAndAdminsUseTheirOwnApis() throws Exception {
        String attempts = "/api/v1/learning-quizzes/%d/attempts".formatted(quizId);
        for (RequestPostProcessor staff : List.of(instructor(), ADMIN)) {
            expectError(send(HttpMethod.POST, CERTIFICATES, "{}", staff), "403", ErrorCode.UNAUTHORIZED);
            expectError(send(HttpMethod.GET, CERTIFICATES, "", staff), "403", ErrorCode.UNAUTHORIZED);
            expectError(send(HttpMethod.POST, attempts, "{}", staff), "403", ErrorCode.UNAUTHORIZED);
        }
        for (RequestPostProcessor other : List.of(instructor(), student())) {
            expectError(revoke("CODE", "Cheating", other), "403", ErrorCode.UNAUTHORIZED);
        }
        expectError(send(HttpMethod.POST, CERTIFICATES, "{}", anonymous()), "401", ErrorCode.UNAUTHENTICATED);
        expectError(send(HttpMethod.GET, CERTIFICATES, "", anonymous()), "401", ErrorCode.UNAUTHENTICATED);
        expectError(send(HttpMethod.POST, attempts, "{}", anonymous()), "401", ErrorCode.UNAUTHENTICATED);
        expectError(revoke("CODE", "Cheating", anonymous()), "401", ErrorCode.UNAUTHENTICATED);
    }
}
