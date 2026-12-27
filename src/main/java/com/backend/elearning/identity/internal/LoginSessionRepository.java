package com.backend.elearning.identity.internal;

import com.backend.elearning.identity.model.LoginSession;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** An account is given as a student id or a user id, with null for the other one. */
public interface LoginSessionRepository extends JpaRepository<LoginSession, UUID> {

    @Query("""
        select s
        from LoginSession s
        where s.id = :id
            and (s.student.id = :studentId or s.user.id = :userId)
            and s.revokedAt is null and s.expiresAt > :now
    """)
    Optional<LoginSession> findActive(
            @Param("id") UUID id,
            @Param("studentId") @Nullable Long studentId,
            @Param("userId") @Nullable Long userId,
            @Param("now") Instant now);

    @Query("""
        select s
        from LoginSession s
        where (s.student.id = :studentId or s.user.id = :userId)
            and s.revokedAt is null and s.expiresAt > :now
        order by s.lastSeenAt desc
    """)
    List<LoginSession> findAllActive(
            @Param("studentId") @Nullable Long studentId,
            @Param("userId") @Nullable Long userId,
            @Param("now") Instant now);

    @Query("""
        select s.id
        from LoginSession s
        where s.id in :ids and s.revokedAt is null and s.expiresAt > :now
    """)
    Set<UUID> findActiveIds(@Param("ids") Collection<UUID> ids, @Param("now") Instant now);

    // The condition is checked again by the database, so requests at the same time write only once.
    @Modifying
    @Query("""
        update LoginSession s
        set s.lastSeenAt = :now
        where s.id = :id and s.lastSeenAt < :seenBefore
    """)
    void updateLastSeen(@Param("id") UUID id, @Param("now") Instant now, @Param("seenBefore") Instant seenBefore);

    @Modifying
    @Query("""
        update LoginSession s
        set s.revokedAt = :now
        where s.id = :id and s.revokedAt is null
    """)
    void revoke(@Param("id") UUID id, @Param("now") Instant now);

    @Modifying
    @Query("""
        update LoginSession s
        set s.revokedAt = :now
        where s.id = :id
            and (s.student.id = :studentId or s.user.id = :userId)
            and s.revokedAt is null and s.expiresAt > :now
    """)
    int revokeOwn(
            @Param("id") UUID id,
            @Param("studentId") @Nullable Long studentId,
            @Param("userId") @Nullable Long userId,
            @Param("now") Instant now);

    @Modifying
    @Query("""
        update LoginSession s
        set s.revokedAt = :now
        where (s.student.id = :studentId or s.user.id = :userId)
            and s.revokedAt is null and s.expiresAt > :now
    """)
    void revokeAll(
            @Param("studentId") @Nullable Long studentId,
            @Param("userId") @Nullable Long userId,
            @Param("now") Instant now);

    @Modifying
    @Query("""
        update LoginSession s
        set s.revokedAt = :now
        where (s.student.id = :studentId or s.user.id = :userId)
            and s.id <> :keptId
            and s.revokedAt is null and s.expiresAt > :now
    """)
    void revokeOthers(
            @Param("keptId") UUID keptId,
            @Param("studentId") @Nullable Long studentId,
            @Param("userId") @Nullable Long userId,
            @Param("now") Instant now);

    @Modifying
    @Query("delete from LoginSession s where s.expiresAt <= :now")
    void deleteExpired(@Param("now") Instant now);
}
