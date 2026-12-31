package com.backend.elearning.media.service;

import com.backend.elearning.media.model.StoredMedia;
import com.backend.elearning.media.model.VideoLinkVM;
import com.backend.elearning.media.model.VideoPostVM;
import com.backend.elearning.media.model.VideoUploadVM;
import com.backend.elearning.media.model.VideoVM;
import java.util.UUID;

public interface VideoService {
    VideoUploadVM createUpload(VideoPostVM request);

    VideoVM complete(UUID id);

    /**
     * Returns a video that the caller may put into a lecture. It is locked until the caller's transaction ends, so that
     * it cannot be deleted as unused in the meantime.
     */
    StoredMedia useInLecture(UUID id);

    /** The caller must have checked the access to the lecture. */
    VideoLinkVM createWatchLink(UUID id);
}
