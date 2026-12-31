package com.backend.elearning.media.internal;

import com.backend.elearning.common.util.UtcClock;
import com.backend.elearning.media.model.EMediaType;
import com.backend.elearning.media.model.StoredMedia;
import com.backend.elearning.media.service.MediaUsage;
import com.backend.elearning.media.service.VideoUsage;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionOperations;

/** Deletes videos, images and files that nothing has used for a day, including unfinished uploads. */
@Slf4j
@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class UnusedMediaRemoval {

    StoredMediaRepository mediaRepository;
    VideoUsage videoUsage;
    List<MediaUsage> mediaUsages;
    MediaStorage mediaStorage;
    TransactionOperations transaction;
    UtcClock clock;
    AtomicBoolean running = new AtomicBoolean();

    /** Uses its own thread, because slow answers from S3 would hold up the other jobs. */
    @Scheduled(
            initialDelayString = "${unused-media-removal.initial-delay}",
            fixedDelayString = "${unused-media-removal.interval}")
    public void start() {
        if (running.compareAndSet(false, true)) {
            Thread.ofVirtual().name("unused-media-removal").start(() -> {
                try {
                    removeUnused();
                } catch (RuntimeException exception) {
                    log.error("Could not remove unused media", exception);
                } finally {
                    running.set(false);
                }
            });
        }
    }

    public void removeUnused() {
        List<StoredMedia> all = mediaRepository.findAll();
        // Read before anything is deleted, so that a failure in one module stops the whole run.
        Set<UUID> usedVideos = videoUsage.findUsedIds();
        Set<UUID> usedPublicMedia = findUsedPublicMedia();
        for (StoredMedia media : all) {
            Set<UUID> used = media.getType() == EMediaType.VIDEO ? usedVideos : usedPublicMedia;
            try {
                if (media.getDeletedAt() == null && used.contains(media.getId())) {
                    if (media.getUnusedSince() != null) {
                        mediaRepository.markUsed(media.getId());
                    }
                } else if (Boolean.TRUE.equals(transaction.execute(_ -> startDeletion(media.getId())))) {
                    deleteFile(media);
                    mediaRepository.deleteRow(media.getId());
                }
            } catch (RuntimeException exception) {
                // The others must still be deleted. This one is tried again in the next run.
                log.error("Could not remove unused media {}", media.getId(), exception);
            }
        }
    }

    /** Returns whether the file can be deleted, also when an earlier run failed to do it. */
    private boolean startDeletion(UUID id) {
        Optional<StoredMedia> locked = mediaRepository.findByIdForUpdate(id);
        if (locked.isEmpty()) {
            return false;
        }
        StoredMedia media = locked.get();
        if (media.getDeletedAt() != null) {
            return true;
        }
        Instant now = clock.now();
        if (media.getUnusedSince() != null && media.getUnusedSince().isAfter(now.minus(MediaConstant.KEPT_UNUSED))) {
            return false;
        }
        // Asked again after the lock, because the media may have been used in the meantime.
        if (isUsed(media)) {
            return false;
        }
        if (media.getUnusedSince() == null) {
            media.setUnusedSince(now);
            return false;
        }
        media.setDeletedAt(now);
        return true;
    }

    private boolean isUsed(StoredMedia media) {
        return media.getType() == EMediaType.VIDEO
                ? videoUsage.isUsed(media.getId())
                : findUsedPublicMedia().contains(media.getId());
    }

    /** The images and files whose links are in a field or text. */
    private Set<UUID> findUsedPublicMedia() {
        return mediaUsages.stream()
                .flatMap(usage -> usage.findUsedIds().stream())
                .collect(Collectors.toSet());
    }

    private void deleteFile(StoredMedia media) {
        if (media.getType() == EMediaType.VIDEO) {
            mediaStorage.deleteVideo(media.getId());
        } else {
            mediaStorage.delete(media.getId().toString());
        }
    }
}
