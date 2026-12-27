package com.backend.elearning.course.internal;

import com.backend.elearning.course.model.Quiz;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface QuizRepository extends JpaRepository<Quiz, Long> {

    @Query("""
            select distinct q.id
            from Answer a
            join a.question.quiz q
            where a.correct = true and q.section.course.id = :courseId and q.deletedAt is null
            """)
    Set<Long> findGradableIdsByCourseId(@Param("courseId") Long courseId);

    @Query("select s.section.course.id from Quiz s where s.id = :id and s.deletedAt is null")
    Optional<Long> findCourseId(@Param("id") Long id);

    Optional<Quiz> findByIdAndDeletedAtIsNull(Long id);

    @Query(value = """
            select q
            from Quiz q
            left join fetch q.section
            where q.id = :id and q.deletedAt is null
            """)
    Optional<Quiz> findByIdReturnSection(@Param("id") Long id);

    @Query(value = """
            select l
            from Quiz l
            left join fetch l.section s
            where s.id = :sectionId and l.deletedAt is null
            """)
    List<Quiz> findBySectionId(@Param("sectionId") Long sectionId);

    @Query("""
            select new com.backend.elearning.course.internal.QuizTotals(s.course.id, count(q))
            from Quiz q
            join q.section s
            where s.course.id in :courseIds and q.deletedAt is null
            group by s.course.id
            """)
    List<QuizTotals> findTotals(@Param("courseIds") Collection<Long> courseIds);

    @Query(value = """
            select q
            from Quiz q
            left join fetch q.questions
            where q.id = :id
            """)
    Optional<Quiz> findByIdReturnQuestions(@Param("id") Long id);
}
