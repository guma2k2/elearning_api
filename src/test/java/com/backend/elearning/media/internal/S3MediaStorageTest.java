package com.backend.elearning.media.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.media.model.EMediaType;
import com.backend.elearning.media.model.Media;
import com.backend.elearning.media.model.PresignedUploadVM;
import com.backend.elearning.media.model.VideoUploadVM;
import java.net.URI;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@ExtendWith(MockitoExtension.class)
class S3MediaStorageTest {

    private static final S3Properties PROPERTIES =
            new S3Properties("ap-southeast-1", "test-bucket", URI.create("https://cdn.example.com/"));

    private static final UUID VIDEO_ID = UUID.fromString("0b0c1c5e-6a0e-4a53-9d5c-0f6f3f8f7a11");

    @Mock
    private S3Client s3Client;

    private S3Presigner s3Presigner;
    private S3MediaStorage storage;

    @BeforeEach
    void setUp() {
        s3Presigner = S3Presigner.builder()
                .region(Region.of(PROPERTIES.region()))
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test")))
                .build();
        storage = new S3MediaStorage(s3Client, s3Presigner, PROPERTIES, new CloudFrontProperties("K1", "placeholder"));
    }

    @AfterEach
    void tearDown() {
        s3Presigner.close();
    }

    @Test
    void uploadStoresTheFileAndReturnsItsPublicUrl() {
        MockMultipartFile file = new MockMultipartFile("file", "photo.png", "image/png", new byte[] {1, 2, 3});

        Media media = storage.upload(file, "abc", EMediaType.IMAGE, "image/png");

        ArgumentCaptor<PutObjectRequest> request = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(s3Client).putObject(request.capture(), any(RequestBody.class));
        assertThat(request.getValue().bucket()).isEqualTo("test-bucket");
        assertThat(request.getValue().key()).isEqualTo("media/abc");
        assertThat(request.getValue().contentType()).isEqualTo("image/png");
        assertThat(request.getValue().contentLength()).isEqualTo(3L);
        assertThat(request.getValue().contentDisposition()).isNull();
        assertThat(media.getUrl()).isEqualTo("https://cdn.example.com/media/abc");
        assertThat(media.getFileName()).isEqualTo("photo.png");
    }

    @Test
    void otherFilesAreStoredAsDownloads() {
        storage.upload(
                new MockMultipartFile("file", "a.html", "text/html", new byte[] {1}),
                "abc",
                EMediaType.FILE,
                "text/html");

        ArgumentCaptor<PutObjectRequest> request = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(s3Client).putObject(request.capture(), any(RequestBody.class));
        assertThat(request.getValue().contentDisposition()).isEqualTo("attachment");
    }

    @Test
    void uploadFailureDoesNotExposeAwsDetails() {
        when(s3Client.putObject(any(PutObjectRequest.class), any(RequestBody.class)))
                .thenThrow(SdkClientException.create("arn:aws:iam::123456789012:user/someone"));

        assertThatThrownBy(() -> storage.upload(
                        new MockMultipartFile("file", "a.png", "image/png", new byte[] {1}),
                        "abc",
                        EMediaType.IMAGE,
                        "image/png"))
                .isInstanceOfSatisfying(ApplicationException.class, ex -> {
                    assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.MEDIA_UPLOAD_FAILED);
                    assertThat(ex.getMessage()).doesNotContain("123456789012");
                });
    }

    @Test
    void presignedUploadSignsTypeSizeAndNoOverwrite() {
        PresignedUploadVM upload = storage.presignUpload("abc", EMediaType.IMAGE, "image/png", 500L);

        assertThat(upload.headers())
                .containsEntry("content-type", "image/png")
                .containsEntry("content-length", "500")
                .containsEntry("if-none-match", "*")
                .doesNotContainKey("host");
        assertThat(upload.uploadUrl()).contains("/media/abc?").contains("X-Amz-Expires=600");
        assertThat(upload.url()).isEqualTo("https://cdn.example.com/media/abc");
    }

    @Test
    void videoUploadNeedsOnlyTheDocumentedHeaders() {
        VideoUploadVM upload = storage.presignVideoUpload(VIDEO_ID, "video/mp4", 500L);

        assertThat(upload.headers())
                .containsExactlyInAnyOrderEntriesOf(
                        Map.of("content-type", "video/mp4", "content-length", "500", "if-none-match", "*"));
        assertThat(upload.uploadUrl()).contains("/videos/" + VIDEO_ID + "?").contains("X-Amz-Expires=600");
    }

    @Test
    void onlyAMissingFileCountsAsNotUploaded() {
        when(s3Client.headObject(any(HeadObjectRequest.class)))
                .thenReturn(HeadObjectResponse.builder().build())
                .thenThrow(NoSuchKeyException.builder().statusCode(404).build())
                .thenThrow(S3Exception.builder().statusCode(403).build())
                .thenThrow(SdkClientException.create("timeout"));

        assertThat(storage.videoExists(VIDEO_ID)).isTrue();
        assertThat(storage.videoExists(VIDEO_ID)).isFalse();
        for (int i = 0; i < 2; i++) {
            assertThatThrownBy(() -> storage.videoExists(VIDEO_ID))
                    .isInstanceOfSatisfying(
                            ApplicationException.class,
                            ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.MEDIA_UPLOAD_FAILED));
        }
    }

    @Test
    void theSigningKeyCanBeAPemFileOrOneLine() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        byte[] key = generator.generateKeyPair().getPrivate().getEncoded();
        String pem = "-----BEGIN PRIVATE KEY-----\n%s\n-----END PRIVATE KEY-----\n"
                .formatted(Base64.getMimeEncoder().encodeToString(key));

        String expected = sign(Base64.getEncoder().encodeToString(key));

        assertThat(expected).startsWith("https://cdn.example.com/videos/" + VIDEO_ID + "?Expires=1800000000&");
        assertThat(sign(pem)).isEqualTo(expected);
        assertThatThrownBy(() -> sign("placeholder"))
                .isInstanceOfSatisfying(
                        ApplicationException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.MEDIA_UPLOAD_FAILED));
    }

    private String sign(String key) {
        return new S3MediaStorage(s3Client, s3Presigner, PROPERTIES, new CloudFrontProperties("K1", key))
                .signVideoUrl(VIDEO_ID, Instant.ofEpochSecond(1_800_000_000));
    }
}
