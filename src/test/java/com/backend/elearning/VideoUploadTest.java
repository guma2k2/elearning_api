package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.CourseStatus;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.User;
import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;

/** Uploading videos and putting them into lectures (spec 016, part A1). */
@ExtendWith(OutputCaptureExtension.class)
class VideoUploadTest extends VideoApiTest {

    private static final long TWO_GB = 2L * 1024 * 1024 * 1024;

    @Test
    void onlyStaffGetAnUploadLink() throws Exception {
        for (RequestPostProcessor staff : List.of(asStaff(owner), asStaff(savedAdmin()))) {
            ResultActions response = requestUpload("video/mp4", 1000, staff)
                    .andExpect(jsonPath("$.status").value("200"))
                    .andExpect(jsonPath("$.data.headers['content-type']").value("video/mp4"))
                    .andExpect(jsonPath("$.data.headers['content-length']").value("1000"))
                    .andExpect(jsonPath("$.data.headers['if-none-match']").value("*"));
            String body = response.andReturn().getResponse().getContentAsString();
            String id = JsonPath.read(body, "$.data.id");
            assertThat(JsonPath.<String>read(body, "$.data.upload_url")).contains("/videos/" + id + "?");
            assertThat(Instant.parse(JsonPath.read(body, "$.data.expires_at")))
                    .isBetween(Instant.now().plusSeconds(570), Instant.now().plusSeconds(601));
            assertThat(video(UUID.fromString(id)).getUploadedAt()).isNull();
        }
        expectError(requestUpload("video/mp4", 1000, as(enrolledStudent, "STUDENT")), "403", ErrorCode.UNAUTHORIZED);
        expectError(requestUpload("video/mp4", 1000, anonymous()), "401", ErrorCode.UNAUTHENTICATED);
    }

    @ParameterizedTest
    @ValueSource(strings = {"video/quicktime", "image/png", ""})
    void otherTypesAreRefused(String contentType) throws Exception {
        expectError(requestUpload(contentType, 1000, asStaff(owner)), "400", ErrorCode.MEDIA_TYPE_NOT_ALLOWED);
    }

    @Test
    void aVideoCanHaveUpTo2Gb() throws Exception {
        requestUpload("video/webm", TWO_GB, asStaff(owner))
                .andExpect(jsonPath("$.status").value("200"));
        expectError(requestUpload("video/webm", TWO_GB + 1, asStaff(owner)), "400", ErrorCode.MAX_UPLOAD_SIZE_EXCEEDED);
        expectError(requestUpload("video/webm", 0, asStaff(owner)), "400", ErrorCode.BAD_REQUEST);
    }

    @Test
    void completeNeedsTheFileAndCanBeRepeated() throws Exception {
        UUID id = startUpload(asStaff(owner));

        ResultActions missing = complete(id, asStaff(owner));
        expectError(missing, "400", ErrorCode.VIDEO_NOT_UPLOADED);
        missing.andExpect(jsonPath("$.message").value("Video %s is not uploaded yet".formatted(id)));
        assertThat(video(id).getUploadedAt()).isNull();

        putFileOnS3(id);
        RequestPostProcessor instructor = asStaff(owner);
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<ResultActions>> together = List.of(
                    executor.submit(() -> complete(id, instructor)), executor.submit(() -> complete(id, instructor)));
            for (Future<ResultActions> response : together) {
                expectCompleted(response.get(30, TimeUnit.SECONDS), id);
            }
        }
        expectCompleted(complete(id, instructor), id);
        assertThat(video(id).getUploadedAt()).isNotNull();
    }

    private static void expectCompleted(ResultActions response, UUID id) throws Exception {
        response.andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath("$.data.id").value(id.toString()))
                .andExpect(jsonPath("$.data.file_name").value("intro.mp4"))
                .andExpect(jsonPath("$.data.size_bytes").value(1000));
    }

    @Test
    void anS3FailureDoesNotMakeTheVideoReady() throws Exception {
        UUID id = startUpload(asStaff(owner));
        doThrow(S3Exception.builder().statusCode(503).build()).when(s3Client).headObject(any(HeadObjectRequest.class));

        expectError(complete(id, asStaff(owner)), "400", ErrorCode.MEDIA_UPLOAD_FAILED);

        assertThat(video(id).getUploadedAt()).isNull();
    }

    /** The reason is only in the log (spec 017, rule 24). */
    @Test
    void anS3FailureDoesNotShowTheReason(CapturedOutput output) throws Exception {
        UUID id = startUpload(asStaff(owner));
        doThrow(S3Exception.builder()
                        .statusCode(403)
                        .message("Denied for secret-bucket")
                        .build())
                .when(s3Client)
                .headObject(any(HeadObjectRequest.class));

        complete(id, asStaff(owner)).andExpect(jsonPath("$.message").value("Media operation failed"));
        complete(id, request -> {
                    request.addHeader(HttpHeaders.ACCEPT_LANGUAGE, "vi");
                    return asStaff(owner).postProcessRequest(request);
                })
                .andExpect(jsonPath("$.message").value("Không xử lý được file"));

        assertThat(output).contains("S3 request failed", "Denied for secret-bucket");
    }

    @Test
    void onlyTheUploaderAndAdminsCanUseAVideo() throws Exception {
        UUID id = startUpload(asStaff(otherInstructor));
        putFileOnS3(id);
        expectError(complete(id, asStaff(owner)), "400", ErrorCode.VIDEO_NOT_FOUND);
        expectError(complete(UUID.randomUUID(), ADMIN), "400", ErrorCode.VIDEO_NOT_FOUND);
        expectCompleted(complete(id, ADMIN), id);

        expectLectureRefused(quoted(id), asStaff(owner), ErrorCode.VIDEO_NOT_FOUND);

        for (HttpMethod method : List.of(HttpMethod.POST, HttpMethod.PUT)) {
            String path = method == HttpMethod.POST ? LECTURES : LECTURES + "/" + lectureId;
            send(method, path, lectureBody("By an admin", quoted(id)), ADMIN)
                    .andExpect(jsonPath("$.status").value("200"))
                    .andExpect(jsonPath("$.data.video_id").value(id.toString()));
        }
        changeLecture(lectureId, "New title", quoted(id), asStaff(owner))
                .andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath("$.data.title").value("New title"));
        assertThat(lecture().getVideoId()).isEqualTo(id);
    }

    @Test
    void aLectureOnlyTakesReadyVideos() throws Exception {
        UUID unfinished = startUpload(asStaff(owner));

        expectLectureRefused(quoted(unfinished), asStaff(owner), ErrorCode.VIDEO_NOT_UPLOADED);
        expectLectureRefused(quoted(unfinished), ADMIN, ErrorCode.VIDEO_NOT_UPLOADED);
        expectLectureRefused(quoted(UUID.randomUUID()), asStaff(owner), ErrorCode.VIDEO_NOT_FOUND);
        expectLectureRefused("\"https://cdn.example.com/videos/a.mp4\"", asStaff(owner), ErrorCode.BAD_REQUEST);

        putFileOnS3(unfinished);
        complete(unfinished, asStaff(owner));
        changeLecture(lectureId, "Changed", quoted(unfinished), asStaff(owner))
                .andExpect(jsonPath("$.data.video_id").value(unfinished.toString()));
    }

    private void expectLectureRefused(String video, RequestPostProcessor caller, ErrorCode expected) throws Exception {
        String path = LECTURES + "/" + lectureId;
        expectError(send(HttpMethod.POST, LECTURES, lectureBody("Refused", video), caller), "400", expected);
        expectError(send(HttpMethod.PUT, path, lectureBody("Refused", video), caller), "400", expected);
        assertThat(entityManager
                        .createQuery("select l.title from Lecture l where l.section.id = :id", String.class)
                        .setParameter("id", sectionId)
                        .getResultList())
                .containsExactly("First lecture");
        assertThat(lecture().getVideoId()).isEqualTo(videoId);
    }

    /** Clients may send an empty text to remove a video. */
    @ParameterizedTest
    @ValueSource(strings = {"null", "\"\"", "\" \""})
    void noVideoIsAllowedUnlessTheCourseOnSaleHasNoOther(String none) throws Exception {
        expectError(changeLecture(lectureId, "Changed", none, asStaff(owner)), "400", ErrorCode.COURSE_NOT_READY);
        assertThat(lecture().getVideoId()).isEqualTo(videoId);

        updateCourse(course -> course.setStatus(CourseStatus.UNPUBLISHED));
        changeLecture(lectureId, "Changed", none, asStaff(owner))
                .andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath("$.data.video_id").isEmpty());
        assertThat(lecture().getVideoId()).isNull();
    }

    private String savedAdmin() {
        String email = "admin-" + UUID.randomUUID();
        transaction.executeWithoutResult(_ -> entityManager.persist(User.builder()
                .email(email)
                .firstName("Ad")
                .lastName("Min")
                .active(true)
                .role(ERole.ROLE_ADMIN)
                .build()));
        return email;
    }
}
