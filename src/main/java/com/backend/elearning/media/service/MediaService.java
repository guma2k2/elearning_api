package com.backend.elearning.media.service;

import com.backend.elearning.media.model.Media;
import com.backend.elearning.media.model.PresignedUploadPostVM;
import com.backend.elearning.media.model.PresignedUploadVM;
import org.springframework.web.multipart.MultipartFile;

public interface MediaService {
    Media uploadFile(MultipartFile multipartFile, String type);

    PresignedUploadVM createPresignedUpload(PresignedUploadPostVM request);

    String getUrlById(String uuid);

    void deleteFile(String uuid);

    byte[] downloadFile(String fileUrl);
}
