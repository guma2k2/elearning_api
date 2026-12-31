package com.backend.elearning.media.service;

import com.backend.elearning.media.model.Media;
import com.backend.elearning.media.model.PresignedUploadPostVM;
import com.backend.elearning.media.model.PresignedUploadVM;
import java.util.UUID;
import org.springframework.web.multipart.MultipartFile;

public interface MediaService {
    Media uploadFile(MultipartFile multipartFile, String type);

    PresignedUploadVM createPresignedUpload(PresignedUploadPostVM request);

    String getUrlById(String uuid);

    void deleteFile(UUID id);

    byte[] downloadFile(String fileUrl);
}
