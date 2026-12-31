package com.backend.elearning.identity.internal;

import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.User;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    List<User> findByRoleAndActiveTrue(ERole role);

    // Locked because an update writes the whole row and would undo a change saved at the same time.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") Long id);

    // Waits for a deletion of the user, and makes one wait until what is saved for the user is committed.
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select u from User u where u.email = :email")
    Optional<User> findByEmailForShare(@Param("email") String email);

    @Query("select u.email, u.password, u.active, u.totp.confirmedAt from User u where u.id = :id")
    Optional<AccountCredentials> findCredentials(@Param("id") Long id);

    @Query(value = """
            SELECT COUNT(1)
            FROM User u
            WHERE u.email = :email AND (:id is null or u.id != :id)
            """)
    Long countByExistedEmail(@Param("email") String email, @Param("id") Long id);

    @Query("""
        select count(u) > 0
        from User u
        where lower(u.email) = lower(:email) and (:id is null or u.id != :id)
    """)
    boolean existsByEmailIgnoringCase(@Param("email") String email, @Param("id") Long id);

    @Query(value = """
            select c
            from User c
            where COALESCE(:keyword, '') = '' OR LOWER(c.email) LIKE LOWER(CONCAT('%', :keyword, '%'))
            """)
    Page<User> findAllCustom(Pageable pageable, @Param("keyword") String keyword);

    @Query("""
        select u
        from User u
        where u.id = :id
    """)
    Optional<User> findByIdCustom(@Param("id") Long id);

    @Modifying
    @Query("""
        update
        User s
        set s.active = :status
        where s.id = :id
    """)
    int updateStatusUser(@Param("status") boolean status, @Param("id") Long userId);

    @Query(value = """
            select distinct cast(found.id[1] as uuid)
            from "user" t
            cross join lateral regexp_matches(
                lower(concat_ws(' ', t.photo, t.headline)), :pattern, 'g') as found(id)
            """, nativeQuery = true)
    Set<UUID> findMediaIds(@Param("pattern") String pattern);
}
