package com.backend.elearning.media.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.ratelimit.RateLimitRule;
import com.backend.elearning.common.ratelimit.RateLimiter;
import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.media.model.EMediaType;
import com.backend.elearning.media.model.Media;
import com.backend.elearning.media.model.PresignedUploadPostVM;
import com.backend.elearning.media.model.PresignedUploadVM;
import com.backend.elearning.media.model.StoredMedia;
import com.backend.elearning.media.service.MediaService;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.util.unit.DataSize;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Service
public class MediaServiceImpl implements MediaService {

    private final MediaStorage mediaStorage;
    private final RestClient restClient;
    private final RateLimiter rateLimiter;
    private final StorageSpace storageSpace;
    private final StoredMediaRepository mediaRepository;
    private final DataSize maxFileSize;

    public MediaServiceImpl(
            MediaStorage mediaStorage,
            RestClient restClient,
            RateLimiter rateLimiter,
            StorageSpace storageSpace,
            StoredMediaRepository mediaRepository,
            @Value("${spring.servlet.multipart.max-file-size}") DataSize maxFileSize) {
        this.mediaStorage = mediaStorage;
        this.restClient = restClient;
        this.rateLimiter = rateLimiter;
        this.storageSpace = storageSpace;
        this.mediaRepository = mediaRepository;
        this.maxFileSize = maxFileSize;
    }

    @Override
    public Media uploadFile(MultipartFile multipartFile, String type) {
        rateLimiter.consume(RateLimitRule.UPLOAD, SecurityUtils.currentUserEmail());
        EMediaType mediaType = EMediaType.from(type);
        String contentType = checkUpload(mediaType, multipartFile.getContentType(), multipartFile.getSize());
        // The row stays when S3 fails, because the file may have arrived anyway. It is then removed as unused.
        UUID id = reserveSpace(mediaType, contentType, multipartFile.getSize());
        return mediaStorage.upload(multipartFile, id.toString(), mediaType, contentType);
    }

    @Override
    public PresignedUploadVM createPresignedUpload(PresignedUploadPostVM request) {
        rateLimiter.consume(RateLimitRule.UPLOAD, SecurityUtils.currentUserEmail());
        EMediaType mediaType = EMediaType.from(request.type());
        String contentType = checkUpload(mediaType, request.contentType(), request.contentLength());
        UUID id = reserveSpace(mediaType, contentType, request.contentLength());
        return mediaStorage.presignUpload(id.toString(), mediaType, contentType, request.contentLength());
    }

    @Override
    public String getUrlById(String uuid) {
        return mediaStorage.getUrl(uuid);
    }

    @Override
    public void deleteFile(UUID id) {
        mediaStorage.delete(id.toString());
        mediaRepository.deleteRowUnlessVideo(id);
    }

    @Override
    public byte[] downloadFile(String fileUrl) {
        URI uri = checkDownloadUrl(fileUrl);
        try {
            return restClient.get().uri(uri).retrieve().body(byte[].class);
        } catch (RestClientException e) {
            log.error("Could not download a file", e);
            throw new ApplicationException(ErrorCode.MEDIA_UPLOAD_FAILED);
        }
    }

    private UUID reserveSpace(EMediaType type, String contentType, long size) {
        UUID id = UUID.randomUUID();
        storageSpace.reserve(StoredMedia.builder()
                .id(id)
                .type(type)
                .contentType(contentType)
                .sizeBytes(size)
                .build());
        return id;
    }

    /** Returns the content type to store. */
    private String checkUpload(EMediaType type, String declaredContentType, long size) {
        String contentType = checkContentType(type, declaredContentType);
        if (type != EMediaType.IMAGE && SecurityUtils.currentUserHasAuthority(ERole.ROLE_STUDENT.name())) {
            throw new ApplicationException(ErrorCode.UNAUTHORIZED);
        }
        DataSize maxSize = type == EMediaType.IMAGE ? MediaConstant.MAX_IMAGE_SIZE : maxFileSize;
        if (size > maxSize.toBytes()) {
            throw new ApplicationException(ErrorCode.MAX_UPLOAD_SIZE_EXCEEDED);
        }
        return contentType;
    }

    private String checkContentType(EMediaType type, String declaredContentType) {
        String contentType = StringUtils.hasText(declaredContentType)
                ? declaredContentType.split(";")[0].trim().toLowerCase(Locale.ROOT)
                : MediaConstant.DEFAULT_CONTENT_TYPE;
        // SVG images can carry scripts.
        boolean allowed =
                MediaConstant.CONTENT_TYPE_PATTERN.matcher(contentType).matches()
                        && switch (type) {
                            // Videos have their own upload.
                            case VIDEO -> false;
                            case IMAGE ->
                                contentType.startsWith(MediaConstant.IMAGE_CONTENT_TYPE_PREFIX)
                                        && !contentType.startsWith(MediaConstant.SVG_CONTENT_TYPE_PREFIX);
                            // Files are public, and videos must not be.
                            case FILE -> !contentType.startsWith(MediaConstant.VIDEO_CONTENT_TYPE_PREFIX);
                        };
        if (!allowed) {
            throw new ApplicationException(ErrorCode.MEDIA_TYPE_NOT_ALLOWED, contentType);
        }
        return contentType;
    }

    // Only our own storage may be fetched; any other address could reach internal services. The exact path keeps out
    // videos, which are private and too large for the memory of the server.
    private URI checkDownloadUrl(String fileUrl) {
        try {
            URI uri = new URI(fileUrl);
            boolean publicFile = MediaConstant.Cloudinary.DELIVERY_HOST.equalsIgnoreCase(uri.getHost())
                    || mediaStorage.getDeliveryHost().equalsIgnoreCase(uri.getHost())
                            && MediaConstant.S3
                                    .PUBLIC_PATH_PATTERN
                                    .matcher(uri.getRawPath())
                                    .matches();
            if (MediaConstant.HTTPS_SCHEME.equalsIgnoreCase(uri.getScheme()) && publicFile && uri.getPort() == -1) {
                return uri;
            }
        } catch (URISyntaxException _) {
            throw new ApplicationException(ErrorCode.MEDIA_URL_NOT_ALLOWED);
        }
        throw new ApplicationException(ErrorCode.MEDIA_URL_NOT_ALLOWED);
    }
}
