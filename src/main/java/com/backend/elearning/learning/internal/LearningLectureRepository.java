package com.backend.elearning.learning.internal;

import com.backend.elearning.learning.model.LearningLecture;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface LearningLectureRepository extends JpaRepository<LearningLecture, Long> {

    /** Returns 1 when the row is new. Waits for another request that is adding the same row. */
    @Modifying
    @Query(nativeQuery = true, value = """
        insert into learning_lecture (student_id, lecture_id, access_time, finished, watching_second, watched_second)
        values (:studentId, :lectureId, :accessTime, false, 0, 0)
        on conflict (student_id, lecture_id) do nothing
    """)
    int insertIfAbsent(
            @Param("studentId") Long studentId,
            @Param("lectureId") Long lectureId,
            @Param("accessTime") LocalDateTime accessTime);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from LearningLecture p where p.student.id = :studentId and p.lecture.id = :lectureId")
    Optional<LearningLecture> findForUpdate(@Param("studentId") Long studentId, @Param("lectureId") Long lectureId);

    @Query("""
        select new com.backend.elearning.learning.internal.ItemProgress(
            p.lecture.id, p.finished, p.watchingSecond, p.accessTime)
        from LearningLecture p
        where p.student.email = :email and p.lecture.section.course.id = :courseId
    """)
    List<ItemProgress> findProgress(@Param("email") String email, @Param("courseId") Long courseId);
}
