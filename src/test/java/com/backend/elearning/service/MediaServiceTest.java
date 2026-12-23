package com.backend.elearning.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.ratelimit.RateLimitRule;
import com.backend.elearning.common.ratelimit.RateLimiter;
import com.backend.elearning.media.internal.MediaServiceImpl;
import com.backend.elearning.media.internal.MediaStorage;
import com.backend.elearning.media.model.EMediaType;
import com.backend.elearning.media.model.PresignedUploadPostVM;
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
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.util.unit.DataSize;
import org.springframework.web.client.RestClient;

@ExtendWith(MockitoExtension.class)
class MediaServiceTest {

    private static final String EMAIL = "teacher@example.com";

    @Mock
    private MediaStorage mediaStorage;

    @Mock
    private RateLimiter rateLimiter;

    private MockRestServiceServer server;
    private MediaServiceImpl mediaService;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        mediaService = new MediaServiceImpl(mediaStorage, builder.build(), rateLimiter, DataSize.ofBytes(1000));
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
    @CsvSource({"image,image/svg+xml", "image,text/html", "video,image/png", "file,not a type", "unknown,image/png"})
    void uploadRejectsFilesThatDoNotMatchTheirType(String type, String contentType) {
        assertFails(
                () -> mediaService.uploadFile(new MockMultipartFile("file", "a", contentType, new byte[] {1}), type),
                ErrorCode.MEDIA_TYPE_NOT_ALLOWED);
        verifyNoInteractions(mediaStorage);
    }

    @Test
    void presignedUploadRejectsFilesOverTheLimit() {
        assertFails(
                () -> mediaService.createPresignedUpload(new PresignedUploadPostVM("video", "video/mp4", 1001)),
                ErrorCode.MAX_UPLOAD_SIZE_EXCEEDED);
        verifyNoInteractions(mediaStorage);
    }

    @Test
    void presignedUploadCountsTowardsTheUploadLimit() {
        doThrow(new ApplicationException(ErrorCode.TOO_MANY_REQUESTS, 5))
                .when(rateLimiter)
                .consume(RateLimitRule.UPLOAD, EMAIL);

        assertFails(
                () -> mediaService.createPresignedUpload(new PresignedUploadPostVM("video", "video/mp4", 10)),
                ErrorCode.TOO_MANY_REQUESTS);
        verifyNoInteractions(mediaStorage);
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://cdn.example.com/media/abc", "https://res.cloudinary.com/demo/image/upload/a.png"})
    void downloadFetchesFilesFromOurStorage(String url) {
        server.expect(requestTo(url)).andRespond(withSuccess(new byte[] {7}, MediaType.APPLICATION_OCTET_STREAM));

        assertThat(mediaService.downloadFile(url)).containsExactly(7);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "http://169.254.169.254/latest/meta-data/",
                "http://cdn.example.com/media/abc",
                "https://evil.example.com/a",
                "https://cdn.example.com@evil.example.com/a",
                "https://cdn.example.com:8443/a",
                "file:///etc/passwd",
                "not a url"
            })
    void downloadRejectsOtherAddresses(String url) {
        assertFails(() -> mediaService.downloadFile(url), ErrorCode.MEDIA_URL_NOT_ALLOWED);
        server.verify();
    }

    private void assertFails(ThrowingCallable call, ErrorCode errorCode) {
        assertThatThrownBy(call)
                .isInstanceOfSatisfying(
                        ApplicationException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(errorCode));
    }
}
