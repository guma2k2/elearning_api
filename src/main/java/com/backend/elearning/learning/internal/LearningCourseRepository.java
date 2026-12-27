package com.backend.elearning.learning.internal;

import com.backend.elearning.learning.model.LearningCourse;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface LearningCourseRepository extends JpaRepository<LearningCourse, Long> {

    boolean existsByCourseId(Long courseId);

    @Query("""
        select lc
        from LearningCourse lc
        join fetch lc.course c
        join fetch lc.student s
        left join fetch c.sections
        where s.email  = :email
    """)
    List<LearningCourse> findByStudentEmail(@Param("email") String email);

    @Query("""
        select count (lc.id)
        from LearningCourse lc
        join lc.course c
        join lc.student
        where c.id = :courseId
    """)
    Long countStudentByCourseId(@Param("courseId") Long courseId);

    // Works for a student enrolled twice, which the database does not prevent.
    boolean existsByStudentEmailAndCourseId(String email, Long courseId);

    @Query("select lc.course.id from LearningCourse lc where lc.student.email = :email and lc.course.id in :courseIds")
    Set<Long> findEnrolledCourseIds(@Param("email") String email, @Param("courseIds") Collection<Long> courseIds);

    boolean existsByStudentIdAndCourseId(Long studentId, Long courseId);

    @Query("""
        select count(1)
        from LearningCourse lc
        join lc.course c
        join c.user u
        where u.email = :email
    """)
    long countStudentByInstructorEmail(@Param("email") String email);

    @Query("""
        select lc
        from LearningCourse lc
        join lc.course c
        where c.id = :courseId
    """)
    List<LearningCourse> findByCourseId(@Param("courseId") Long courseId);
}
