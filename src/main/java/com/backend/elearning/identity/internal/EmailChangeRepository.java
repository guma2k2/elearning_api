package com.backend.elearning.identity.internal;

import com.backend.elearning.identity.model.EmailChange;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface EmailChangeRepository extends JpaRepository<EmailChange, Long> {

    Optional<EmailChange> findByStudentId(Long studentId);
}
