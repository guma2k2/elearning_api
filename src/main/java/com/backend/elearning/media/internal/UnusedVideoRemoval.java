package com.backend.elearning.media.internal;

import com.backend.elearning.common.util.VietnamClock;
import com.backend.elearning.media.model.Video;
import com.backend.elearning.media.service.VideoUsage;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionOperations;

/** Deletes videos that no visible lecture has used for a day, including unfinished uploads. */
@Slf4j
@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class UnusedVideoRemoval {

    VideoRepository videoRepository;
    VideoUsage videoUsage;
    MediaStorage mediaStorage;
    TransactionOperations transaction;
    VietnamClock clock;
    AtomicBoolean running = new AtomicBoolean();

    /** Uses its own thread, because slow answers from S3 would hold up the other jobs. */
    @Scheduled(
            initialDelayString = "${unused-video-removal.initial-delay}",
            fixedDelayString = "${unused-video-removal.interval}")
    public void start() {
        if (running.compareAndSet(false, true)) {
            Thread.ofVirtual().name("unused-video-removal").start(() -> {
                try {
                    removeUnused();
                } catch (RuntimeException exception) {
                    log.error("Could not remove unused videos", exception);
                } finally {
                    running.set(false);
                }
            });
        }
    }

    public void removeUnused() {
        Set<UUID> unused = new HashSet<>(videoRepository.findIds());
        unused.removeAll(videoUsage.findUsedIds());
        for (UUID id : unused) {
            try {
                if (Boolean.TRUE.equals(transaction.execute(_ -> startDeletion(id)))) {
                    mediaStorage.deleteVideo(id);
                    videoRepository.deleteRow(id);
                }
            } catch (RuntimeException exception) {
                // The other videos must still be deleted. This one is tried again in the next run.
                log.error("Could not remove unused video {}", id, exception);
            }
        }
    }

    /** Returns whether the file can be deleted, also when an earlier run failed to do it. */
    private boolean startDeletion(UUID id) {
        Optional<Video> locked = videoRepository.findByIdForUpdate(id);
        if (locked.isEmpty()) {
            return false;
        }
        Video video = locked.get();
        if (video.getDeletedAt() != null) {
            return true;
        }
        // Asked again after the lock, because the video may have been put into a lecture in the meantime.
        if (videoUsage.isUsed(id)) {
            return false;
        }
        LocalDateTime now = clock.now();
        if (video.getUnusedSince() == null) {
            video.setUnusedSince(now);
            return false;
        }
        if (video.getUnusedSince().isAfter(now.minus(MediaConstant.Video.KEPT_UNUSED))) {
            return false;
        }
        video.setDeletedAt(now);
        return true;
    }
}
