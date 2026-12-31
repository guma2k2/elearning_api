package com.backend.elearning.identity.internal;

import com.backend.elearning.identity.model.Student;
import jakarta.persistence.LockModeType;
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
import org.springframework.transaction.annotation.Transactional;

@Repository
public interface StudentRepository extends JpaRepository<Student, Long> {
    Optional<Student> findByEmail(String email);

    boolean existsByEmailIgnoreCase(String email);

    // Locked because a profile save writes the whole row and would undo a change saved at the same time.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Student s where s.id = :id")
    Optional<Student> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Student s where s.email = :email")
    Optional<Student> findByEmailForUpdate(@Param("email") String email);

    @Query("select s.email, s.password, s.active, s.totp.confirmedAt from Student s where s.id = :id")
    Optional<AccountCredentials> findCredentials(@Param("id") Long id);

    // Writes only its own columns, so it cannot undo an email or password change saved at the same time.
    // Does nothing to a verified account, so a code cannot undo a deactivation by an admin.
    @Modifying
    @Transactional
    @Query("""
        update Student s
        set s.active = true, s.emailVerified = true
        where s.id = :id and s.emailVerified = false
    """)
    void activate(@Param("id") Long id);

    @Query("""
        select count(1)
        from Student s
        where s.emailVerified = true
    """)
    long findTotalStudents();

    // Once an admin has decided the status, a verification code must no longer change it.
    @Modifying
    @Query("""
        update
        Student s
        set s.active = :status, s.emailVerified = true
        where s.id = :id
    """)
    int updateStatusStudent(@Param("status") boolean status, @Param("id") Long studentId);

    @Query(value = """
            select c
            from Student c
            where LOWER(c.email) LIKE LOWER(CONCAT('%', :keyword, '%'))
            """)
    Page<Student> findAllWithKeyword(Pageable pageable, @Param("keyword") String keyword);

    @Query(value = """
            SELECT COUNT(1)
            FROM Student u
            WHERE u.email = :email AND (:id is null or u.id != :id)
            """)
    Long countByExistedEmail(String email, Long id);

    @Query(value = """
            select distinct cast(found.id[1] as uuid)
            from student t
            cross join lateral regexp_matches(
                lower(concat_ws(' ', t.photo)), :pattern, 'g') as found(id)
            """, nativeQuery = true)
    Set<UUID> findMediaIds(@Param("pattern") String pattern);
}
