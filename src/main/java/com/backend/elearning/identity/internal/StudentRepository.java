package com.backend.elearning.identity.internal;

import com.backend.elearning.identity.model.Student;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.Optional;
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

    // Locked because a profile save writes the whole row and would undo a change saved at the same time.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Student s where s.id = :id")
    Optional<Student> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Student s where s.email = :email")
    Optional<Student> findByEmailForUpdate(@Param("email") String email);

    // These two write only their own columns, so they cannot undo an email or password change saved at the same time.
    @Modifying
    @Transactional
    @Query("""
        update Student s
        set s.verificationCode = :code, s.verificationCodeExpiresAt = :expiresAt
        where s.id = :id
    """)
    void updateVerificationCode(
            @Param("id") Long id, @Param("code") String code, @Param("expiresAt") LocalDateTime expiresAt);

    @Modifying
    @Transactional
    @Query("""
        update Student s
        set s.active = true, s.verificationCode = null, s.verificationCodeExpiresAt = null
        where s.id = :id
    """)
    void activate(@Param("id") Long id);

    Optional<Student> findByVerificationCode(String verificationCode);

    @Query("""
        select count(1)
        from Student
    """)
    long findTotalStudents();

    @Modifying
    @Query("""
        update
        Student s
        set s.active = :status
        where s.id = :id
    """)
    void updateStatusStudent(@Param("status") boolean status, @Param("id") Long studentId);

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
}
