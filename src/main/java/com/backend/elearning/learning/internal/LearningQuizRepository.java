package com.backend.elearning.learning.internal;

import com.backend.elearning.learning.model.LearningQuiz;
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
public interface LearningQuizRepository extends JpaRepository<LearningQuiz, Long> {

    /** Returns 1 when the row is new. Waits for another request that is adding the same row. */
    @Modifying
    @Query(nativeQuery = true, value = """
        insert into learning_quiz (student_id, quiz_id, access_time, finished)
        values (:studentId, :quizId, :accessTime, false)
        on conflict (student_id, quiz_id) do nothing
    """)
    int insertIfAbsent(
            @Param("studentId") Long studentId,
            @Param("quizId") Long quizId,
            @Param("accessTime") LocalDateTime accessTime);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from LearningQuiz p where p.student.id = :studentId and p.quiz.id = :quizId")
    Optional<LearningQuiz> findForUpdate(@Param("studentId") Long studentId, @Param("quizId") Long quizId);

    @Query("""
        select new com.backend.elearning.learning.internal.ItemProgress(
            p.quiz.id, p.finished, 0, p.accessTime)
        from LearningQuiz p
        where p.student.email = :email and p.quiz.section.course.id = :courseId
    """)
    List<ItemProgress> findProgress(@Param("email") String email, @Param("courseId") Long courseId);
}
