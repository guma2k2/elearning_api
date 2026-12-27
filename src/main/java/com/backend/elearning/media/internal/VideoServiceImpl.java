package com.backend.elearning.media.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.ratelimit.RateLimitRule;
import com.backend.elearning.common.ratelimit.RateLimiter;
import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.common.util.VietnamClock;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.User;
import com.backend.elearning.media.model.Video;
import com.backend.elearning.media.model.VideoLinkVM;
import com.backend.elearning.media.model.VideoPostVM;
import com.backend.elearning.media.model.VideoUploadVM;
import com.backend.elearning.media.model.VideoVM;
import com.backend.elearning.media.service.VideoService;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** No transaction is open while S3 is asked. */
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class VideoServiceImpl implements VideoService {

    VideoRepository videoRepository;
    MediaStorage mediaStorage;
    RateLimiter rateLimiter;
    VideoProperties properties;
    VietnamClock clock;

    @Override
    public VideoUploadVM createUpload(VideoPostVM request) {
        rateLimiter.consume(RateLimitRule.UPLOAD, SecurityUtils.currentUserEmail());
        if (!MediaConstant.Video.CONTENT_TYPES.contains(request.contentType())) {
            throw new ApplicationException(ErrorCode.MEDIA_TYPE_NOT_ALLOWED, request.contentType());
        }
        if (request.contentLength() > properties.maxSize().toBytes()) {
            throw new ApplicationException(ErrorCode.MAX_UPLOAD_SIZE_EXCEEDED);
        }
        UUID id = UUID.randomUUID();
        VideoUploadVM upload = mediaStorage.presignVideoUpload(id, request.contentType(), request.contentLength());
        videoRepository.save(Video.builder()
                .id(id)
                .uploadedBy(currentStaff())
                .fileName(request.fileName())
                .contentType(request.contentType())
                .sizeBytes(request.contentLength())
                .build());
        return upload;
    }

    @Override
    public VideoVM complete(UUID id) {
        Video video = videoRepository
                .findByIdAndDeletedAtIsNull(id)
                .filter(VideoServiceImpl::belongsToCaller)
                .orElseThrow(() -> new ApplicationException(ErrorCode.VIDEO_NOT_FOUND, id));
        if (video.getUploadedAt() == null) {
            if (!mediaStorage.videoExists(id)) {
                throw new ApplicationException(ErrorCode.VIDEO_NOT_UPLOADED, id);
            }
            if (videoRepository.markUploaded(id, clock.now()) == 0) {
                throw new ApplicationException(ErrorCode.VIDEO_NOT_FOUND, id);
            }
        }
        return new VideoVM(id, video.getFileName(), video.getSizeBytes());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Video useInLecture(UUID id) {
        Video video = videoRepository
                .findByIdForUpdate(id)
                .filter(found -> found.getDeletedAt() == null && belongsToCaller(found))
                .orElseThrow(() -> new ApplicationException(ErrorCode.VIDEO_NOT_FOUND, id));
        if (video.getUploadedAt() == null) {
            throw new ApplicationException(ErrorCode.VIDEO_NOT_UPLOADED, id);
        }
        video.setUnusedSince(null);
        return video;
    }

    @Override
    public VideoLinkVM createWatchLink(UUID id) {
        // The signature stores whole seconds, and both must show the same time.
        Instant expiresAt = Instant.now().plus(properties.linkTtl()).truncatedTo(ChronoUnit.SECONDS);
        return new VideoLinkVM(mediaStorage.signVideoUrl(id, expiresAt), expiresAt);
    }

    /** Compared by id, because a student and a staff account can share an email. */
    private static boolean belongsToCaller(Video video) {
        return SecurityUtils.currentUserHasAuthority(ERole.ROLE_ADMIN.name())
                || video.getUploadedBy() != null
                        && video.getUploadedBy().getId().equals(currentStaff().getId());
    }

    private static User currentStaff() {
        return (User) SecurityUtils.currentAccount();
    }
}
