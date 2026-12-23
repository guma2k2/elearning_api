package com.backend.elearning.media.internal;
import com.backend.elearning.media.model.Media;
import com.backend.elearning.media.service.MediaService;
import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class MediaServiceImpl implements MediaService {

    private final Cloudinary cloudinary;

    private final RestClient restClient;

    public MediaServiceImpl(Cloudinary cloudinary, RestClient restClient) {
        this.cloudinary = cloudinary;
        this.restClient = restClient;
    }


    @Override
    public Media saveOrUpdateFile(MultipartFile multipartFile, String uuid, String type) {
        try {
            HashMap<String, String> map = new HashMap<>();
            String fileId = "";
            if (!uuid.isEmpty()) {
                fileId = uuid;
            } else {
                fileId = UUID.randomUUID().toString();
            }
            map.put("public_id", fileId);
            map.put("resource_type", "auto");
            Map uploadResult = cloudinary.uploader()
                    .upload(multipartFile.getBytes(), map);
            String url = uploadResult
                    .get("secure_url")
                    .toString();
            Media media =  Media.builder()
                    .id(fileId)
                    .url(url)
                    .fileName(multipartFile.getOriginalFilename())
                    .build();
            if (type.equals("video")) {
                String duration = uploadResult.get("duration").toString();
                media.setDuration(duration);
            }
            return media;
        } catch (IOException e) {
            throw new ApplicationException(ErrorCode.INVALID_INPUT, e.getMessage());
        }
    }

    @Override
    public String getUrlById(String uuid) {
        return cloudinary.url() // Add any transformations if needed
                .generate(uuid);
    }

    @Override
    public void deleteFile(String uuid) {
        try {
            cloudinary.uploader().destroy(uuid, ObjectUtils.emptyMap());
        } catch (IOException e) {
            throw new ApplicationException(ErrorCode.INVALID_INPUT, e.getMessage());
        }
    }

    @Override
    public byte[] downloadFile(String fileUrl) {
        try {
            return restClient.get()
                    .uri(fileUrl)
                    .retrieve()
                    .body(byte[].class);
        } catch (RestClientException e) {
            throw new ApplicationException(ErrorCode.MEDIA_UPLOAD_FAILED, e.getMessage());
        }
    }


}
