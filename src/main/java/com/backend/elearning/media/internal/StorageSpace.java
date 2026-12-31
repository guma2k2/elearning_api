package com.backend.elearning.media.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.media.model.StoredMedia;
import com.backend.elearning.media.service.MediaStorageService;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** The storage that all videos, images and files share. */
@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class StorageSpace {

    StoredMediaRepository mediaRepository;
    MediaStorageService mediaStorageService;

    /** Takes the space before the file is uploaded. It is free again once the row is deleted. */
    @Transactional
    public void reserve(StoredMedia media) {
        long limit = mediaStorageService.getSettings().maxTotalSize().toBytes();
        mediaRepository.lockStorage();
        if (mediaRepository.sumSizes() + media.getSizeBytes() > limit) {
            throw new ApplicationException(ErrorCode.MEDIA_STORAGE_FULL);
        }
        mediaRepository.save(media);
    }
}
