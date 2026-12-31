package com.backend.elearning.media.internal;

import com.backend.elearning.media.model.EMediaType;
import com.backend.elearning.media.model.StoredMedia;
import jakarta.persistence.LockModeType;
import java.time.Instant;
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
public interface StoredMediaRepository extends JpaRepository<StoredMedia, UUID> {

    Optional<StoredMedia> findByIdAndTypeAndDeletedAtIsNull(UUID id, EMediaType type);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from StoredMedia m where m.id = :id")
    Optional<StoredMedia> findByIdForUpdate(@Param("id") UUID id);

    /**
     * Held until the transaction ends, so that several uploads cannot take the same free space. A row lock is not
     * enough, because a new upload has no row yet.
     */
    @Query(value = "select 1 from pg_advisory_xact_lock(hashtext('media.storage'))", nativeQuery = true)
    Integer lockStorage();

    @Query("select coalesce(sum(m.sizeBytes), 0) from StoredMedia m")
    long sumSizes();

    /** Returns 0 when the video is being deleted. */
    @Transactional
    @Modifying
    @Query("update StoredMedia m set m.uploadedAt = :now where m.id = :id and m.deletedAt is null")
    int markUploaded(@Param("id") UUID id, @Param("now") Instant now);

    @Transactional
    @Modifying
    @Query("update StoredMedia m set m.unusedSince = null where m.id = :id and m.deletedAt is null")
    void markUsed(@Param("id") UUID id);

    /** A query, because deleting the entity would fail when another server already deleted the row. */
    @Transactional
    @Modifying
    @Query("delete from StoredMedia m where m.id = :id")
    void deleteRow(@Param("id") UUID id);

    @Transactional
    @Modifying
    @Query("delete from StoredMedia m where m.id = :id and m.type <> EMediaType.VIDEO")
    void deleteRowUnlessVideo(@Param("id") UUID id);
}
