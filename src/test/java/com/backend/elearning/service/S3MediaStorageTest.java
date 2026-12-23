package com.backend.elearning.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.media.internal.S3MediaStorage;
import com.backend.elearning.media.internal.S3Properties;
import com.backend.elearning.media.model.EMediaType;
import com.backend.elearning.media.model.Media;
import com.backend.elearning.media.model.PresignedUploadVM;
import java.net.URI;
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
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@ExtendWith(MockitoExtension.class)
class S3MediaStorageTest {

    private static final S3Properties PROPERTIES =
            new S3Properties("ap-southeast-1", "test-bucket", URI.create("https://cdn.example.com/"));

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
        storage = new S3MediaStorage(s3Client, s3Presigner, PROPERTIES);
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
        PresignedUploadVM upload = storage.presignUpload("abc", EMediaType.VIDEO, "video/mp4", 500L);

        assertThat(upload.headers())
                .containsEntry("content-type", "video/mp4")
                .containsEntry("content-length", "500")
                .containsEntry("if-none-match", "*")
                .doesNotContainKey("host");
        assertThat(upload.uploadUrl()).contains("/media/abc?").contains("X-Amz-Expires=600");
        assertThat(upload.url()).isEqualTo("https://cdn.example.com/media/abc");
    }
}
