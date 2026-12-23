package com.backend.elearning.media.controller;
import com.backend.elearning.media.model.Media;
import com.backend.elearning.media.model.PresignedUploadPostVM;
import com.backend.elearning.media.model.PresignedUploadVM;
import com.backend.elearning.media.service.MediaService;
import com.backend.elearning.common.response.ApiResponse;

import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/medias")
@Slf4j
public class MediaController {

    private final MediaService mediaService;

    public MediaController(MediaService mediaService) {
        this.mediaService = mediaService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<Media>> save (@RequestParam("file") MultipartFile multipartFile,
                                       @RequestParam("type") String type) {
        Media media = mediaService.uploadFile(multipartFile, type);
        return ResponseEntity.ok(ApiResponse.success(media));
    }

    @PostMapping("/presigned-upload")
    public ResponseEntity<ApiResponse<PresignedUploadVM>> createPresignedUpload (
            @Valid @RequestBody PresignedUploadPostVM request
    ) {
        return ResponseEntity.ok(ApiResponse.success(mediaService.createPresignedUpload(request)));
    }

    @GetMapping("/download")
    public ResponseEntity<byte[]> downloadFile(@RequestParam String fileUrl, @RequestParam String fileName) {
        byte[] fileBytes = mediaService.downloadFile(fileUrl);

        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + fileName);
        headers.set(HttpHeaders.CONTENT_TYPE, "application/octet-stream");

        return new ResponseEntity<>(fileBytes, headers, HttpStatus.OK);
    }


    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<String>> get (@PathVariable("id") String id) {
        String url = mediaService.getUrlById(id);
        return ResponseEntity.ok(ApiResponse.success(url));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> delete (@PathVariable("id") String id) {
        mediaService.deleteFile(id);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }
}
