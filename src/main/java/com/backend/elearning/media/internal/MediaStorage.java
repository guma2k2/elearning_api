package com.backend.elearning.media.internal;

import com.backend.elearning.media.model.EMediaType;
import com.backend.elearning.media.model.Media;
import com.backend.elearning.media.model.PresignedUploadVM;
import com.backend.elearning.media.model.VideoUploadVM;
import java.time.Instant;
import java.util.UUID;
import org.springframework.web.multipart.MultipartFile;

/** Images and files are public. Videos are kept apart from them and need a signed link. */
public interface MediaStorage {
    Media upload(MultipartFile file, String id, EMediaType type, String contentType);

    PresignedUploadVM presignUpload(String id, EMediaType type, String contentType, long contentLength);

    String getUrl(String id);

    String getDeliveryHost();

    void delete(String id);

    VideoUploadVM presignVideoUpload(UUID id, String contentType, long contentLength);

    boolean videoExists(UUID id);

    String signVideoUrl(UUID id, Instant expiresAt);

    void deleteVideo(UUID id);
}
