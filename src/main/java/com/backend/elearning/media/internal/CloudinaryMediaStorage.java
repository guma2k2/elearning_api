package com.backend.elearning.media.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.media.model.EMediaType;
import com.backend.elearning.media.model.Media;
import com.backend.elearning.media.model.PresignedUploadVM;
import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import java.io.IOException;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(
        name = MediaConstant.STORAGE_PROPERTY,
        havingValue = MediaConstant.Cloudinary.STORAGE,
        matchIfMissing = true)
public class CloudinaryMediaStorage implements MediaStorage {

    private final Cloudinary cloudinary;

    @Override
    public Media upload(MultipartFile file, String id, EMediaType type, String contentType) {
        try {
            Map<?, ?> uploadResult =
                    cloudinary.uploader().upload(file.getBytes(), Map.of("public_id", id, "resource_type", "auto"));
            Media media = Media.builder()
                    .id(id)
                    .url(uploadResult.get("secure_url").toString())
                    .fileName(file.getOriginalFilename())
                    .build();
            if (type == EMediaType.VIDEO) {
                media.setDuration(uploadResult.get("duration").toString());
            }
            return media;
        } catch (IOException e) {
            throw new ApplicationException(ErrorCode.MEDIA_UPLOAD_FAILED, e.getMessage());
        }
    }

    @Override
    public PresignedUploadVM presignUpload(String id, EMediaType type, String contentType, long contentLength) {
        throw new ApplicationException(ErrorCode.PRESIGNED_UPLOAD_NOT_SUPPORTED);
    }

    @Override
    public String getUrl(String id) {
        return cloudinary.url().generate(id);
    }

    @Override
    public String getDeliveryHost() {
        return MediaConstant.Cloudinary.DELIVERY_HOST;
    }

    @Override
    public void delete(String id) {
        try {
            cloudinary.uploader().destroy(id, ObjectUtils.emptyMap());
        } catch (IOException e) {
            throw new ApplicationException(ErrorCode.MEDIA_UPLOAD_FAILED, e.getMessage());
        }
    }
}
