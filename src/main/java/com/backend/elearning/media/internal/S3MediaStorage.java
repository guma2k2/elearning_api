package com.backend.elearning.media.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.media.model.EMediaType;
import com.backend.elearning.media.model.Media;
import com.backend.elearning.media.model.PresignedUploadVM;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = MediaConstant.STORAGE_PROPERTY, havingValue = MediaConstant.S3.STORAGE)
public class S3MediaStorage implements MediaStorage {

    private final S3Client s3Client;
    private final S3Presigner s3Presigner;
    private final S3Properties properties;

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
        try {
            PresignedPutObjectRequest presigned = s3Presigner.presignPutObject(
                    presign -> presign.signatureDuration(MediaConstant.S3.PRESIGNED_UPLOAD_TTL)
                            .putObjectRequest(putRequest(id, type, contentType, contentLength)));
            Map<String, String> headers = presigned.signedHeaders().entrySet().stream()
                    .filter(header -> !MediaConstant.S3.HOST_HEADER.equalsIgnoreCase(header.getKey()))
                    .collect(Collectors.toMap(Map.Entry::getKey, header -> String.join(",", header.getValue())));
            return new PresignedUploadVM(id, presigned.url().toString(), headers, getUrl(id), presigned.expiration());
        } catch (SdkException e) {
            throw storageFailure(e);
        }
    }

    @Override
    public String getUrl(String id) {
        return StringUtils.trimTrailingCharacter(properties.publicBaseUrl().toString(), '/') + "/" + key(id);
    }

    @Override
    public String getDeliveryHost() {
        return properties.publicBaseUrl().getHost();
    }

    @Override
    public void delete(String id) {
        try {
            s3Client.deleteObject(request -> request.bucket(properties.bucket()).key(key(id)));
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

    // AWS messages can name the bucket and account, so they are logged instead of returned.
    private ApplicationException storageFailure(Exception e) {
        log.error("S3 request failed", e);
        return new ApplicationException(ErrorCode.MEDIA_UPLOAD_FAILED, "storage is unavailable");
    }
}
