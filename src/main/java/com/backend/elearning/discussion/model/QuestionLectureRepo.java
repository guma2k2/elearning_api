package com.backend.elearning.discussion.model;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface QuestionLectureRepo extends JpaRepository<QuestionLecture, Long> {

    @EntityGraph(attributePaths = {"student", "lecture"})
    Page<QuestionLecture> findByLectureIdAndLectureDeletedAtIsNull(Long lectureId, Pageable pageable);

    @EntityGraph(attributePaths = {"student", "lecture"})
    Page<QuestionLecture> findByLectureSectionIdAndLectureDeletedAtIsNull(Long sectionId, Pageable pageable);

    @EntityGraph(attributePaths = {"student", "lecture"})
    Page<QuestionLecture> findByLectureSectionCourseIdAndLectureDeletedAtIsNull(Long courseId, Pageable pageable);

    @EntityGraph(attributePaths = {"student", "lecture"})
    Optional<QuestionLecture> findByIdAndLectureDeletedAtIsNull(Long id);

    /** Keeps the question from being deleted while it gets an answer, and the other way around. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select q from QuestionLecture q where q.id = :id")
    Optional<QuestionLecture> findByIdForUpdate(@Param("id") Long id);
}
