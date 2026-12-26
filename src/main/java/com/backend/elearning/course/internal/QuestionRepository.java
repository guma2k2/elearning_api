package com.backend.elearning.course.internal;

import com.backend.elearning.course.model.Question;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface QuestionRepository extends JpaRepository<Question, Long> {

    @Query("select s.quiz.section.course.id from Question s where s.id = :id and s.quiz.deletedAt is null")
    Optional<Long> findCourseId(@Param("id") Long id);

    @Query(value = """
            select q
            from Question q
            left join fetch q.quiz quiz
            left join fetch q.answers a
            where quiz.id = :quizId
            """)
    List<Question> findByQuiz(@Param("quizId") Long quizId);

    @Query(value = """
            select q
            from Question q
            left join fetch q.quiz quiz
            left join fetch q.answers a
            where q.id = :id and quiz.deletedAt is null
            """)
    Optional<Question> findByIdReturnAnswers(@Param("id") Long id);
}
