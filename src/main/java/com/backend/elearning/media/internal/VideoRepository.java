package com.backend.elearning.media.internal;

import com.backend.elearning.media.model.Video;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public interface VideoRepository extends JpaRepository<Video, UUID> {

    Optional<Video> findByIdAndDeletedAtIsNull(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Video v where v.id = :id")
    Optional<Video> findByIdForUpdate(@Param("id") UUID id);

    @Query("select v.id from Video v")
    List<UUID> findIds();

    /** Returns 0 when the video is being deleted. */
    @Transactional
    @Modifying
    @Query("update Video v set v.uploadedAt = :now where v.id = :id and v.deletedAt is null")
    int markUploaded(@Param("id") UUID id, @Param("now") LocalDateTime now);

    /** A query, because deleting the entity would fail when another server already deleted the row. */
    @Transactional
    @Modifying
    @Query("delete from Video v where v.id = :id")
    void deleteRow(@Param("id") UUID id);
}
