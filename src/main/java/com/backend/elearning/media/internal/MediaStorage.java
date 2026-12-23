package com.backend.elearning.media.internal;

import com.backend.elearning.media.model.EMediaType;
import com.backend.elearning.media.model.Media;
import com.backend.elearning.media.model.PresignedUploadVM;
import org.springframework.web.multipart.MultipartFile;

public interface MediaStorage {
    Media upload(MultipartFile file, String id, EMediaType type, String contentType);

    PresignedUploadVM presignUpload(String id, EMediaType type, String contentType, long contentLength);

    String getUrl(String id);

    String getDeliveryHost();

    void delete(String id);
}
