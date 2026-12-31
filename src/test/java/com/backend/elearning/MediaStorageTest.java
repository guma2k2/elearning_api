package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.media.model.EMediaType;
import com.backend.elearning.media.service.MediaStorageService;
import com.jayway.jsonpath.JsonPath;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;

/** The storage limits and the upload checks (spec 019, parts A, B and E). */
class MediaStorageTest extends MediaApiTest {

    private static final String SETTINGS = "/api/v1/admin/settings/media-storage";
    private static final long MB = 1024 * 1024;
    private static final long GB = 1024 * MB;
    private static final long DEFAULT_TOTAL = 50 * GB;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private MediaStorageService mediaStorageService;

    private RequestPostProcessor admin;
    private RequestPostProcessor instructor;
    private RequestPostProcessor student;
    private UUID filler;

    @BeforeEach
    void setUp() {
        admin = asStaff(savedAdmin());
        instructor = asStaff(owner);
        student = as(enrolledStudent, "STUDENT");
        deleteSettings();
    }

    /** Other tests share the database. */
    @AfterEach
    void cleanUp() {
        deleteSettings();
        removeFiller();
    }

    @Test
    void theDefaultLimitsApplyUntilTheyAreChanged() throws Exception {
        expectStorage(view(admin), 50, 250);
        assertThat(savedSettings()).isZero();

        expectStorage(change(1, 2, admin), 1, 2);

        expectStorage(view(admin), 1, 2);
        assertThat(jdbcTemplate.queryForObject(
                        "select updated_by from setting where key = 'MEDIA_STORAGE'", String.class))
                .isNotBlank();
        assertThat(jdbcTemplate.queryForObject(
                        "select value::text from setting where key = 'MEDIA_STORAGE'", String.class))
                .isEqualTo("{\"max_total_gb\": 1, \"max_video_mb\": 2}");
        requestUpload("video/mp4", 2 * MB, instructor)
                .andExpect(jsonPath("$.status").value("200"));
        expectError(requestUpload("video/mp4", 2 * MB + 1, instructor), "400", ErrorCode.MAX_UPLOAD_SIZE_EXCEEDED);
    }

    @Test
    void nothingIsInUseWithoutMedia() {
        transaction.executeWithoutResult(status -> {
            jdbcTemplate.update("update lecture set video_id = null");
            jdbcTemplate.update("delete from media");
            assertThat(mediaStorageService.getStorage().usedBytes()).isZero();
            status.setRollbackOnly();
        });
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{}",
                "{\"max_total_gb\": 50}",
                "{\"max_video_mb\": 250}",
                "{\"max_total_gb\": null, \"max_video_mb\": 250}",
                "{\"max_total_gb\": 50, \"max_video_mb\": null}",
                "{\"max_total_gb\": 0, \"max_video_mb\": 250}",
                "{\"max_total_gb\": -1, \"max_video_mb\": 250}",
                "{\"max_total_gb\": 50, \"max_video_mb\": 0}",
                "{\"max_total_gb\": 50, \"max_video_mb\": -1}",
                "{\"max_total_gb\": 10241, \"max_video_mb\": 250}",
                "{\"max_total_gb\": 50, \"max_video_mb\": 5121}",
                "{\"max_total_gb\": 1, \"max_video_mb\": 1025}",
                "{\"max_total_gb\": 1.5, \"max_video_mb\": 250}"
            })
    void invalidLimitsAreRefused(String json) throws Exception {
        change(3, 4, admin);

        expectError(send(HttpMethod.PUT, SETTINGS, json, admin), "400", ErrorCode.BAD_REQUEST);

        expectStorage(view(admin), 3, 4);
    }

    @Test
    void theHighestLimitsAreAccepted() throws Exception {
        expectStorage(change(10_240, 5_120, admin), 10_240, 5_120);
        expectStorage(change(1, 1_024, admin), 1, 1_024);
    }

    @Test
    void instructorsCanViewButOnlyAdminsCanChange() throws Exception {
        expectStorage(view(instructor), 50, 250);
        expectError(view(student), "403", ErrorCode.UNAUTHORIZED);
        for (RequestPostProcessor other : List.of(instructor, student)) {
            expectError(change(1, 1, other), "403", ErrorCode.UNAUTHORIZED);
        }
        expectError(view(anonymous()), "401", ErrorCode.UNAUTHENTICATED);
        expectError(change(1, 1, anonymous()), "401", ErrorCode.UNAUTHENTICATED);
        assertThat(savedSettings()).isZero();
    }

    @Test
    void twoFirstSavesAtOnceBothSucceed() throws Exception {
        for (String status : together(List.of(() -> change(1, 1, admin), () -> change(2, 2, admin)), "$.status")) {
            assertThat(status).isEqualTo("200");
        }
        assertThat(savedSettings()).isEqualTo(1);
    }

    @Test
    void everyUploadCanFillTheStorageExactlyButNotMore() throws Exception {
        for (RequestPostProcessor caller : List.of(instructor, admin, student)) {
            for (Upload upload : uploadsOf(caller)) {
                leaveFree(999);
                long before = usedBytes();
                expectError(upload.send(1000), "400", ErrorCode.MEDIA_STORAGE_FULL);
                assertThat(usedBytes()).isEqualTo(before);

                leaveFree(1000);
                UUID id = idOf(upload.send(1000));
                assertThat(media(id).getSizeBytes()).isEqualTo(1000);
                assertThat(usedBytes()).isEqualTo(DEFAULT_TOTAL);
                expectError(upload.send(1), "400", ErrorCode.MEDIA_STORAGE_FULL);
            }
        }
    }

    @Test
    void aRefusedUploadIsNotSentToS3() throws Exception {
        leaveFree(9);

        expectError(uploadDirectly(EMediaType.IMAGE, "image/png", 10, student), "400", ErrorCode.MEDIA_STORAGE_FULL);

        verify(s3Client, never()).putObject(any(PutObjectRequest.class), any(RequestBody.class));
    }

    @Test
    void theErrorsAreTranslated() throws Exception {
        leaveFree(0);

        requestUpload("video/mp4", 1, inVietnamese(instructor))
                .andExpect(jsonPath("$.message").value("Không còn đủ dung lượng lưu trữ cho file này"));
        change(1, 1_025, inVietnamese(admin))
                .andExpect(jsonPath("$.message").value("max_video_mb không được lớn hơn max_total_gb"));
    }

    @Test
    void theSizeIsCheckedBeforeTheTotal() throws Exception {
        leaveFree(0);

        expectError(requestUpload("video/mp4", 250 * MB + 1, instructor), "400", ErrorCode.MAX_UPLOAD_SIZE_EXCEEDED);
        expectError(
                requestMediaUpload(EMediaType.IMAGE, "image/png", 5 * MB + 1, student),
                "400",
                ErrorCode.MAX_UPLOAD_SIZE_EXCEEDED);
    }

    @Test
    void imagesAndFilesKeepTheirLimits() throws Exception {
        change(50, 1, admin);

        idOf(requestMediaUpload(EMediaType.IMAGE, "image/png", 5 * MB, student));
        idOf(requestMediaUpload(EMediaType.FILE, "application/pdf", 100 * MB, instructor));
        expectError(
                requestMediaUpload(EMediaType.FILE, "application/pdf", 100 * MB + 1, instructor),
                "400",
                ErrorCode.MAX_UPLOAD_SIZE_EXCEEDED);
    }

    @Test
    void aTotalBelowTheUseOnlyRefusesNewUploads() throws Exception {
        UUID started = startUpload(instructor);
        putFileOnS3(started);
        UUID large = saveMediaVideo(300 * MB);
        leaveFree(0);
        long before = usedBytes();

        expectStorage(change(1, 1, admin), 1, 1);

        assertThat(usedBytes()).isEqualTo(before);
        expectError(requestUpload("video/mp4", 1, instructor), "400", ErrorCode.MEDIA_STORAGE_FULL);
        complete(started, instructor).andExpect(jsonPath("$.status").value("200"));
        changeLecture(lectureId, "Changed", quoted(large), instructor)
                .andExpect(jsonPath("$.status").value("200"));
        send(HttpMethod.GET, "/api/v1/lectures/%d/video".formatted(lectureId), "", instructor)
                .andExpect(jsonPath("$.status").value("200"));
    }

    @Test
    void anUploadThatS3RefusedStillCounts() throws Exception {
        long before = usedBytes();
        doThrow(S3Exception.builder().statusCode(500).build())
                .when(s3Client)
                .putObject(any(PutObjectRequest.class), any(RequestBody.class));

        expectError(uploadDirectly(EMediaType.IMAGE, "image/png", 10, student), "400", ErrorCode.MEDIA_UPLOAD_FAILED);

        assertThat(usedBytes()).isEqualTo(before + 10);
    }

    @Test
    void uploadsAtOnceNeverExceedTheTotal() throws Exception {
        leaveFree(1500);
        assertThat(together(tenUploads(), "$.data"))
                .filteredOn(data -> data.equals("media_storage_full"))
                .hasSize(9);
        assertThat(usedBytes()).isEqualTo(DEFAULT_TOTAL - 500);

        leaveFree(10_000);
        assertThat(together(tenUploads(), "$.status")).containsOnly("200").hasSize(10);
        assertThat(usedBytes()).isEqualTo(DEFAULT_TOTAL);
    }

    @Test
    void onlyVideosWorkAsVideos() throws Exception {
        UUID image = saveImage();

        expectError(complete(image, ADMIN), "400", ErrorCode.VIDEO_NOT_FOUND);
        expectError(changeLecture(lectureId, "Changed", quoted(image), ADMIN), "400", ErrorCode.VIDEO_NOT_FOUND);
        expectError(
                requestMediaUpload(EMediaType.VIDEO, "video/mp4", 1, instructor),
                "400",
                ErrorCode.MEDIA_TYPE_NOT_ALLOWED);
        expectError(
                uploadDirectly(EMediaType.VIDEO, "video/mp4", 1, instructor), "400", ErrorCode.MEDIA_TYPE_NOT_ALLOWED);
    }

    @FunctionalInterface
    private interface Upload {
        ResultActions send(int size) throws Exception;
    }

    private List<Upload> uploadsOf(RequestPostProcessor caller) {
        List<Upload> uploads = new ArrayList<>(List.of(
                size -> uploadDirectly(EMediaType.IMAGE, "image/png", size, caller),
                size -> requestMediaUpload(EMediaType.IMAGE, "image/png", size, caller)));
        if (caller != student) {
            uploads.add(size -> requestUpload("video/mp4", size, caller));
            uploads.add(size -> requestMediaUpload(EMediaType.FILE, "application/pdf", size, caller));
        }
        return uploads;
    }

    private List<Callable<ResultActions>> tenUploads() {
        List<Callable<ResultActions>> uploads = new ArrayList<>();
        uploads.addAll(Collections.nCopies(4, () -> requestUpload("video/mp4", 1000, instructor)));
        uploads.addAll(Collections.nCopies(3, () -> uploadDirectly(EMediaType.IMAGE, "image/png", 1000, student)));
        uploads.addAll(
                Collections.nCopies(3, () -> requestMediaUpload(EMediaType.FILE, "application/pdf", 1000, instructor)));
        return uploads;
    }

    private static List<String> together(List<Callable<ResultActions>> requests, String path) throws Exception {
        List<String> values = new ArrayList<>();
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (Future<ResultActions> response : executor.invokeAll(requests)) {
                String body = response.get(30, TimeUnit.SECONDS)
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
                values.add(String.valueOf(JsonPath.<Object>read(body, path)));
            }
        }
        return values;
    }

    /** One large row stands for everything that is stored. */
    private void leaveFree(long bytes) {
        removeFiller();
        filler = saveMedia(EMediaType.FILE, "application/pdf", DEFAULT_TOTAL - bytes - usedBytes());
    }

    private void removeFiller() {
        if (filler != null) {
            jdbcTemplate.update("delete from media where id = ?", filler);
            filler = null;
        }
    }

    private UUID saveMediaVideo(long size) {
        UUID id = saveVideo(owner);
        jdbcTemplate.update("update media set size_bytes = ? where id = ?", size, id);
        return id;
    }

    private ResultActions view(RequestPostProcessor caller) throws Exception {
        return send(HttpMethod.GET, SETTINGS, "", caller);
    }

    private ResultActions change(int totalGb, int videoMb, RequestPostProcessor caller) throws Exception {
        return send(HttpMethod.PUT, SETTINGS, """
                {"max_total_gb": %d, "max_video_mb": %d}""".formatted(totalGb, videoMb), caller);
    }

    private void expectStorage(ResultActions response, int totalGb, int videoMb) throws Exception {
        response.andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath("$.data.length()").value(3))
                .andExpect(jsonPath("$.data.max_total_gb").value(totalGb))
                .andExpect(jsonPath("$.data.max_video_mb").value(videoMb))
                .andExpect(jsonPath("$.data.used_bytes").value(usedBytes()));
    }

    private static RequestPostProcessor inVietnamese(RequestPostProcessor caller) {
        return request -> {
            request.addHeader(HttpHeaders.ACCEPT_LANGUAGE, "vi");
            return caller.postProcessRequest(request);
        };
    }

    private long usedBytes() {
        return jdbcTemplate.queryForObject("select coalesce(sum(size_bytes), 0) from media", Long.class);
    }

    private int savedSettings() {
        return jdbcTemplate.queryForObject("select count(*) from setting where key = 'MEDIA_STORAGE'", Integer.class);
    }

    private void deleteSettings() {
        jdbcTemplate.update("delete from setting where key = 'MEDIA_STORAGE'");
    }
}
