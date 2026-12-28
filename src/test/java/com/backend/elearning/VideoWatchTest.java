package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.CourseStatus;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.User;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.security.Signature;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.util.UriComponentsBuilder;

/** Links for watching videos (spec 016, part A2). */
class VideoWatchTest extends VideoApiTest {

    @Test
    void onlyPeopleWithAccessGetALink() throws Exception {
        for (RequestPostProcessor allowed : List.of(as(enrolledStudent, "STUDENT"), as(owner, "INSTRUCTOR"), ADMIN)) {
            watch(allowed).andExpect(jsonPath("$.status").value("200"));
        }

        transaction.executeWithoutResult(_ -> entityManager.persist(
                Student.builder().email(owner).password("").active(true).build()));
        expectError(watch(as(owner, "STUDENT")), "403", ErrorCode.COURSE_NOT_ENROLLED);
        expectError(watch(as(otherStudent, "STUDENT")), "403", ErrorCode.COURSE_NOT_ENROLLED);
        expectError(watch(as(otherInstructor, "INSTRUCTOR")), "403", ErrorCode.UNAUTHORIZED);
        expectError(watch(anonymous()), "401", ErrorCode.UNAUTHENTICATED);
    }

    @ParameterizedTest
    @EnumSource(CourseStatus.class)
    void theStatusOfTheCourseDoesNotMatter(CourseStatus status) throws Exception {
        updateCourse(course -> course.setStatus(status));

        for (RequestPostProcessor allowed : List.of(as(enrolledStudent, "STUDENT"), ADMIN)) {
            watch(allowed).andExpect(jsonPath("$.status").value("200"));
        }
    }

    @Test
    void aLectureNeedsToExistAndHaveAVideo() throws Exception {
        updateCourse(course -> course.setStatus(CourseStatus.UNPUBLISHED));
        transaction.executeWithoutResult(_ -> lecture().setVideo(null));
        ResultActions withoutVideo = watch(as(enrolledStudent, "STUDENT"));
        expectError(withoutVideo, "400", ErrorCode.LECTURE_HAS_NO_VIDEO);
        withoutVideo.andExpect(jsonPath("$.message").value("Lecture %d has no video".formatted(lectureId)));

        transaction.executeWithoutResult(_ -> lecture().setDeletedAt(Instant.now()));
        expectError(watch(as(enrolledStudent, "STUDENT")), "400", ErrorCode.LECTURE_NOT_FOUND);
    }

    @Test
    void theLinkIsSignedForFourHours() throws Exception {
        Instant before = Instant.now().minusSeconds(1);
        String body =
                watch(as(enrolledStudent, "STUDENT")).andReturn().getResponse().getContentAsString();
        String url = JsonPath.read(body, "$.data.url");
        Instant expiresAt = Instant.parse(JsonPath.read(body, "$.data.expires_at"));
        var query = UriComponentsBuilder.fromUriString(url).build().getQueryParams();

        String file = "https://cdn.example.com/videos/" + videoId;
        assertThat(url).startsWith(file + "?");
        assertThat(expiresAt.minusSeconds(4 * 60 * 60)).isBetween(before, Instant.now());
        assertThat(query.getFirst("Expires")).isEqualTo(String.valueOf(expiresAt.getEpochSecond()));
        assertThat(query.getFirst("Key-Pair-Id")).isEqualTo("placeholder");

        Signature signature = Signature.getInstance("SHA1withRSA");
        signature.initVerify(KEYS.getPublic());
        signature.update("""
                {"Statement":[{"Resource":"%s","Condition":{"DateLessThan":{"AWS:EpochTime":%d}}}]}""".formatted(file, expiresAt.getEpochSecond()).getBytes(StandardCharsets.UTF_8));
        String encoded =
                query.getFirst("Signature").replace('-', '+').replace('_', '=').replace('~', '/');
        assertThat(signature.verify(Base64.getDecoder().decode(encoded))).isTrue();
    }

    @Test
    void otherScreensShowOnlyTheId() throws Exception {
        for (String staffScreen : List.of("courses/" + courseId, "sections/" + sectionId)) {
            expectOnlyTheId(send(HttpMethod.GET, "/api/v1/admin/" + staffScreen, "", asStaff(owner)));
        }
        expectOnlyTheId(
                send(HttpMethod.GET, "/api/v1/courses/%s/learn".formatted(slug), "", as(enrolledStudent, "STUDENT")));

        send(HttpMethod.GET, "/api/v1/courses/" + courseId, "", anonymous())
                .andExpect(jsonPath("$.status").value("200"))
                .andExpect(content().string(not(containsString("video_id"))));
    }

    private void expectOnlyTheId(ResultActions response) throws Exception {
        response.andExpect(jsonPath("$..video_id").value(videoId.toString()))
                .andExpect(content().string(not(containsString("cdn.example.com"))));
    }

    @Test
    void videosOfADeletedStaffAccountCanStillBeWatched() throws Exception {
        String email = "admin-" + UUID.randomUUID();
        Long uploader = transaction.execute(_ -> {
            User admin = User.builder()
                    .email(email)
                    .firstName("Ad")
                    .lastName("Min")
                    .active(true)
                    .role(ERole.ROLE_ADMIN)
                    .build();
            entityManager.persist(admin);
            return admin.getId();
        });
        UUID uploaded = saveVideo(email);
        changeLecture(lectureId, "By an admin", quoted(uploaded), asStaff(email))
                .andExpect(jsonPath("$.status").value("200"));

        String otherAdmin = "admin-" + UUID.randomUUID();
        transaction.executeWithoutResult(_ -> entityManager.persist(User.builder()
                .email(otherAdmin)
                .firstName("Ad")
                .lastName("Min")
                .active(true)
                .role(ERole.ROLE_ADMIN)
                .build()));
        send(HttpMethod.DELETE, "/api/v1/admin/users/" + uploader, "", asStaff(otherAdmin))
                .andExpect(jsonPath("$.status").value("204"));

        assertThat(video(uploaded).getUploadedBy()).isNull();
        watch(as(enrolledStudent, "STUDENT"))
                .andExpect(jsonPath("$.data.url").value(containsString(uploaded.toString())));
        expectError(complete(uploaded, asStaff(owner)), "400", ErrorCode.VIDEO_NOT_FOUND);
    }

    private ResultActions watch(RequestPostProcessor caller) throws Exception {
        return send(HttpMethod.GET, "/api/v1/lectures/%d/video".formatted(lectureId), "", caller);
    }
}
