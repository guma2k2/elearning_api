package com.backend.elearning.media.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.media.model.EMediaType;
import com.backend.elearning.media.model.Media;
import com.backend.elearning.media.model.PresignedUploadVM;
import com.backend.elearning.media.model.VideoUploadVM;
import java.io.IOException;
import java.io.InputStream;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.HttpStatusCode;
import software.amazon.awssdk.services.cloudfront.CloudFrontUtilities;
import software.amazon.awssdk.services.cloudfront.model.CannedSignerRequest;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;

@Slf4j
@Component
@RequiredArgsConstructor
public class S3MediaStorage implements MediaStorage {

    private final S3Client s3Client;
    private final S3Presigner s3Presigner;
    private final S3Properties properties;
    private final CloudFrontProperties cloudFrontProperties;
    private final CloudFrontUtilities cloudFrontUtilities = CloudFrontUtilities.create();

    @Override
    public Media upload(MultipartFile file, String id, EMediaType type, String contentType) {
        try (InputStream content = file.getInputStream()) {
            s3Client.putObject(
                    putRequest(id, type, contentType, file.getSize()),
                    RequestBody.fromInputStream(content, file.getSize()));
        } catch (IOException | SdkException e) {
            throw storageFailure(e);
        }
        return Media.builder()
                .id(id)
                .url(getUrl(id))
                .fileName(file.getOriginalFilename())
                .build();
    }

    @Override
    public PresignedUploadVM presignUpload(String id, EMediaType type, String contentType, long contentLength) {
        PresignedPutObjectRequest presigned = presign(putRequest(id, type, contentType, contentLength));
        return new PresignedUploadVM(
                id, presigned.url().toString(), headersOf(presigned), getUrl(id), presigned.expiration());
    }

    @Override
    public String getUrl(String id) {
        return urlOf(key(id));
    }

    @Override
    public String getDeliveryHost() {
        return properties.publicBaseUrl().getHost();
    }

    @Override
    public void delete(String id) {
        deleteObject(key(id));
    }

    @Override
    public VideoUploadVM presignVideoUpload(UUID id, String contentType, long contentLength) {
        PresignedPutObjectRequest presigned = presign(PutObjectRequest.builder()
                .bucket(properties.bucket())
                .key(videoKey(id))
                .contentType(contentType)
                .contentLength(contentLength)
                .ifNoneMatch(MediaConstant.S3.ANY_ETAG)
                .build());
        return new VideoUploadVM(id, presigned.url().toString(), headersOf(presigned), presigned.expiration());
    }

    @Override
    public boolean videoExists(UUID id) {
        try {
            s3Client.headObject(HeadObjectRequest.builder()
                    .bucket(properties.bucket())
                    .key(videoKey(id))
                    .build());
            return true;
        } catch (S3Exception e) {
            if (e.statusCode() == HttpStatusCode.NOT_FOUND) {
                return false;
            }
            throw storageFailure(e);
        } catch (SdkException e) {
            throw storageFailure(e);
        }
    }

    @Override
    public String signVideoUrl(UUID id, Instant expiresAt) {
        try {
            return cloudFrontUtilities
                    .getSignedUrlWithCannedPolicy(CannedSignerRequest.builder()
                            .resourceUrl(urlOf(videoKey(id)))
                            .keyPairId(cloudFrontProperties.keyPairId())
                            .privateKey(signingKey())
                            .expirationDate(expiresAt)
                            .build())
                    .url();
        } catch (GeneralSecurityException | IllegalArgumentException | SdkException e) {
            throw storageFailure(e);
        }
    }

    @Override
    public void deleteVideo(UUID id) {
        deleteObject(videoKey(id));
    }

    /** Accepts a PEM file, and its Base64 content on one line, because .env files hold one line per value. */
    private PrivateKey signingKey() throws GeneralSecurityException {
        String content = MediaConstant.CloudFront.PEM_FORMATTING
                .matcher(cloudFrontProperties.privateKey())
                .replaceAll("");
        return KeyFactory.getInstance(MediaConstant.CloudFront.KEY_ALGORITHM)
                .generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(content)));
    }

    private PresignedPutObjectRequest presign(PutObjectRequest request) {
        try {
            return s3Presigner.presignPutObject(
                    presign -> presign.signatureDuration(MediaConstant.S3.PRESIGNED_UPLOAD_TTL)
                            .putObjectRequest(request));
        } catch (SdkException e) {
            throw storageFailure(e);
        }
    }

    private static Map<String, String> headersOf(PresignedPutObjectRequest presigned) {
        return presigned.signedHeaders().entrySet().stream()
                .filter(header -> !MediaConstant.S3.HOST_HEADER.equalsIgnoreCase(header.getKey()))
                .collect(Collectors.toMap(Map.Entry::getKey, header -> String.join(",", header.getValue())));
    }

    private void deleteObject(String key) {
        try {
            s3Client.deleteObject(DeleteObjectRequest.builder()
                    .bucket(properties.bucket())
                    .key(key)
                    .build());
        } catch (SdkException e) {
            throw storageFailure(e);
        }
    }

    private PutObjectRequest putRequest(String id, EMediaType type, String contentType, long contentLength) {
        PutObjectRequest.Builder request = PutObjectRequest.builder()
                .bucket(properties.bucket())
                .key(key(id))
                .contentType(contentType)
                .contentLength(contentLength)
                .cacheControl(MediaConstant.S3.CACHE_CONTROL)
                .ifNoneMatch(MediaConstant.S3.ANY_ETAG);
        if (type == EMediaType.FILE) {
            request.contentDisposition(MediaConstant.S3.ATTACHMENT);
        }
        return request.build();
    }

    private String key(String id) {
        return MediaConstant.S3.KEY_PREFIX + id;
    }

    private static String videoKey(UUID id) {
        return MediaConstant.S3.VIDEO_KEY_PREFIX + id;
    }

    private String urlOf(String key) {
        return StringUtils.trimTrailingCharacter(properties.publicBaseUrl().toString(), '/') + "/" + key;
    }

    // AWS messages can name the bucket and account, so they are logged instead of returned.
    private ApplicationException storageFailure(Exception e) {
        log.error("S3 request failed", e);
        return new ApplicationException(ErrorCode.MEDIA_UPLOAD_FAILED, "storage is unavailable");
    }
}
