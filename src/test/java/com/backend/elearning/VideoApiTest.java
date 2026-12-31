package com.backend.elearning;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import com.backend.elearning.common.util.UtcClock;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.User;
import com.backend.elearning.media.model.StoredMedia;
import com.jayway.jsonpath.JsonPath;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.ArgumentMatcher;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/** Shared steps for lecture videos (spec 016, part A), without a real S3 and at a time that the test can set. */
abstract class VideoApiTest extends CourseApiTest {

    protected static final KeyPair KEYS = newKeys();
    protected static final RequestPostProcessor ADMIN = as("admin", "ADMIN");
    protected static final String VIDEOS = "/api/v1/admin/videos";
    protected static final String LECTURES = "/api/v1/admin/lectures";

    @MockitoBean
    protected S3Client s3Client;

    /** Only signs, but would otherwise look for real AWS credentials. */
    @TestBean
    protected S3Presigner s3Presigner;

    @MockitoSpyBean
    protected UtcClock clock;

    static S3Presigner s3Presigner() {
        return S3Presigner.builder()
                .region(Region.AP_SOUTHEAST_1)
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test")))
                .build();
    }

    @DynamicPropertySource
    static void useTheTestKey(DynamicPropertyRegistry registry) {
        registry.add(
                "media.cloudfront.private-key",
                () -> Base64.getEncoder().encodeToString(KEYS.getPrivate().getEncoded()));
    }

    private static KeyPair newKeys() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @BeforeEach
    void startWithoutFiles() {
        when(s3Client.headObject(any(HeadObjectRequest.class)))
                .thenThrow(NoSuchKeyException.builder().statusCode(404).build());
    }

    protected String savedAdmin() {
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

    protected void setTime(LocalDateTime time) {
        doReturn(utc(time)).when(clock).now();
    }

    protected ResultActions send(HttpMethod method, String path, String json, RequestPostProcessor caller)
            throws Exception {
        return mockMvc.perform(request(method, path)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .with(caller));
    }

    protected ResultActions requestUpload(String contentType, long size, RequestPostProcessor caller) throws Exception {
        return send(HttpMethod.POST, VIDEOS, """
                {"file_name": "intro.mp4", "content_type": "%s", "content_length": %d}""".formatted(contentType, size), caller);
    }

    /** An upload that was not completed. */
    protected UUID startUpload(RequestPostProcessor caller) throws Exception {
        String response = requestUpload("video/mp4", 1000, caller)
                .andReturn()
                .getResponse()
                .getContentAsString();
        return UUID.fromString(JsonPath.read(response, "$.data.id"));
    }

    protected void putFileOnS3(UUID id) {
        doReturn(HeadObjectResponse.builder().build()).when(s3Client).headObject(argThat((ArgumentMatcher<
                        HeadObjectRequest>)
                request -> request != null && request.key().equals("videos/" + id)));
    }

    protected ResultActions complete(UUID id, RequestPostProcessor caller) throws Exception {
        return send(HttpMethod.POST, VIDEOS + "/" + id + "/complete", "", caller);
    }

    protected ResultActions changeLecture(Long id, String title, String video, RequestPostProcessor caller)
            throws Exception {
        return send(HttpMethod.PUT, LECTURES + "/" + id, lectureBody(title, video), caller);
    }

    /** The video is a JSON value. */
    protected String lectureBody(String title, String video) {
        return """
                {"title": "%s", "number": 1, "duration": 60, "video": %s, "section_id": %d}""".formatted(title, video, sectionId);
    }

    protected static String quoted(Object value) {
        return "\"" + value + "\"";
    }

    protected Lecture lecture() {
        return entityManager.find(Lecture.class, lectureId);
    }

    protected StoredMedia video(UUID id) {
        return entityManager.find(StoredMedia.class, id);
    }
}
