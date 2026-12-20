package com.backend.elearning.classroom.internal;
import com.backend.elearning.classroom.model.Reference;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ReferenceRepository extends JpaRepository<Reference, Long> {
}
