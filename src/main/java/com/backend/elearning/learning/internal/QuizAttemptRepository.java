package com.backend.elearning.learning.internal;

import com.backend.elearning.learning.model.QuizAttempt;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface QuizAttemptRepository extends JpaRepository<QuizAttempt, Long> {

    /** Rounded down, because both numbers are integers. */
    @Query("""
        select new com.backend.elearning.learning.internal.QuizBestScore(
            a.quiz.id, max(a.correctCount * 100 / a.questionCount))
        from QuizAttempt a
        where a.student.email = :email and a.quiz.section.course.id = :courseId
        group by a.quiz.id
    """)
    List<QuizBestScore> findBestScores(@Param("email") String email, @Param("courseId") Long courseId);
}
