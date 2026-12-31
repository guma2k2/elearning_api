package com.backend.elearning.media.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.ratelimit.RateLimitRule;
import com.backend.elearning.common.ratelimit.RateLimiter;
import com.backend.elearning.media.model.EMediaType;
import com.backend.elearning.media.model.PresignedUploadPostVM;
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.util.unit.DataSize;
import org.springframework.web.client.RestClient;

@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class MediaServiceTest {

    private static final String EMAIL = "teacher@example.com";

    @Mock
    private MediaStorage mediaStorage;

    @Mock
    private RateLimiter rateLimiter;

    @Mock
    private StorageSpace storageSpace;

    @Mock
    private StoredMediaRepository mediaRepository;

    private MockRestServiceServer server;
    private MediaServiceImpl mediaService;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        mediaService = new MediaServiceImpl(
                mediaStorage, builder.build(), rateLimiter, storageSpace, mediaRepository, DataSize.ofMegabytes(100));
        lenient().when(mediaStorage.getDeliveryHost()).thenReturn("cdn.example.com");
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(EMAIL, null));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void uploadPassesTheCheckedTypeToStorage() {
        MockMultipartFile file = new MockMultipartFile("file", "a.png", "image/png", new byte[] {1});

        mediaService.uploadFile(file, "image");

        verify(rateLimiter).consume(RateLimitRule.UPLOAD, EMAIL);
        verify(mediaStorage).upload(eq(file), anyString(), eq(EMediaType.IMAGE), eq("image/png"));
    }

    @ParameterizedTest
    @CsvSource({
        "image,image/svg+xml",
        "image,text/html",
        "image,video/mp4",
        "video,video/mp4",
        "VIDEO,video/webm",
        "file,video/mp4",
        "FILE,Video/MP4; codecs=avc1",
        "file,not a type",
        "unknown,image/png"
    })
    void bothUploadsRefuseVideosAndFilesThatDoNotMatchTheirType(String type, String contentType) {
        for (String role : List.of("ROLE_STUDENT", "ROLE_INSTRUCTOR", "ROLE_ADMIN")) {
            logIn(role);
            for (ThrowingCallable upload : bothUploads(type, contentType, 1)) {
                assertFails(upload, ErrorCode.MEDIA_TYPE_NOT_ALLOWED);
            }
        }
        verifyNoInteractions(mediaStorage, storageSpace);
    }

    @ParameterizedTest
    @CsvSource({
        "ROLE_STUDENT,image,image/png,5242880,",
        "ROLE_STUDENT,image,image/png,5242881,MAX_UPLOAD_SIZE_EXCEEDED",
        "ROLE_STUDENT,file,application/pdf,1,UNAUTHORIZED",
        "ROLE_INSTRUCTOR,image,image/png,5242881,MAX_UPLOAD_SIZE_EXCEEDED",
        "ROLE_INSTRUCTOR,file,application/pdf,104857600,",
        "ROLE_ADMIN,file,application/pdf,104857600,",
        "ROLE_ADMIN,file,application/pdf,104857601,MAX_UPLOAD_SIZE_EXCEEDED"
    })
    void bothUploadsHaveTheSameLimits(String role, String type, String contentType, long size, ErrorCode expected) {
        logIn(role);
        for (ThrowingCallable upload : bothUploads(type, contentType, size)) {
            if (expected == null) {
                assertThatCode(upload).doesNotThrowAnyException();
            } else {
                assertFails(upload, expected);
            }
        }
    }

    private List<ThrowingCallable> bothUploads(String type, String contentType, long size) {
        // Only says its size, so that no test needs 100 MB of memory.
        MockMultipartFile file = new MockMultipartFile("file", "a", contentType, new byte[] {1}) {
            @Override
            public long getSize() {
                return size;
            }
        };
        return List.of(
                () -> mediaService.uploadFile(file, type),
                () -> mediaService.createPresignedUpload(new PresignedUploadPostVM(type, contentType, size)));
    }

    private static void logIn(String role) {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(EMAIL, null, role));
    }

    @Test
    void presignedUploadCountsTowardsTheUploadLimit() {
        doThrow(new ApplicationException(ErrorCode.TOO_MANY_REQUESTS, 5))
                .when(rateLimiter)
                .consume(RateLimitRule.UPLOAD, EMAIL);

        assertFails(
                () -> mediaService.createPresignedUpload(new PresignedUploadPostVM("image", "image/png", 10)),
                ErrorCode.TOO_MANY_REQUESTS);
        verifyNoInteractions(mediaStorage, storageSpace);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "https://cdn.example.com/media/0b0c1c5e-6a0e-4a53-9d5c-0f6f3f8f7a11",
                "https://res.cloudinary.com/demo/image/upload/a.png"
            })
    void downloadFetchesFilesFromOurStorage(String url) {
        server.expect(requestTo(url)).andRespond(withSuccess(new byte[] {7}, MediaType.APPLICATION_OCTET_STREAM));

        assertThat(mediaService.downloadFile(url)).containsExactly(7);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "http://169.254.169.254/latest/meta-data/",
                "http://cdn.example.com/media/0b0c1c5e-6a0e-4a53-9d5c-0f6f3f8f7a11",
                "https://cdn.example.com/videos/0b0c1c5e-6a0e-4a53-9d5c-0f6f3f8f7a11?Expires=1800000000&Signature=abc&Key-Pair-Id=K1",
                "https://cdn.example.com/media/../videos/0b0c1c5e-6a0e-4a53-9d5c-0f6f3f8f7a11",
                "https://cdn.example.com/media/%2e%2e/videos/0b0c1c5e-6a0e-4a53-9d5c-0f6f3f8f7a11",
                "https://cdn.example.com/media/abc",
                "https://cdn.example.com/media/0b0c1c5e-6a0e-4a53-9d5c-0f6f3f8f7a11/",
                "https://cdn.example.com",
                "https://evil.example.com/a",
                "https://cdn.example.com@evil.example.com/media/0b0c1c5e-6a0e-4a53-9d5c-0f6f3f8f7a11",
                "https://cdn.example.com:8443/media/0b0c1c5e-6a0e-4a53-9d5c-0f6f3f8f7a11",
                "file:///etc/passwd",
                "not a url"
            })
    void downloadRejectsOtherAddresses(String url) {
        assertFails(() -> mediaService.downloadFile(url), ErrorCode.MEDIA_URL_NOT_ALLOWED);
        server.verify();
    }

    @Test
    void aFailedDownloadIsLoggedWithItsReason(CapturedOutput output) {
        String url = "https://cdn.example.com/media/0b0c1c5e-6a0e-4a53-9d5c-0f6f3f8f7a11";
        server.expect(requestTo(url)).andRespond(withServerError().body("secret-bucket"));

        assertFails(() -> mediaService.downloadFile(url), ErrorCode.MEDIA_UPLOAD_FAILED);

        assertThat(output).contains("Could not download a file", "secret-bucket");
    }

    private void assertFails(ThrowingCallable call, ErrorCode errorCode) {
        assertThatThrownBy(call)
                .isInstanceOfSatisfying(
                        ApplicationException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(errorCode));
    }
}
