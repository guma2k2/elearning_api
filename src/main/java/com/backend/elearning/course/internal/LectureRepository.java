package com.backend.elearning.course.internal;

import com.backend.elearning.course.model.Lecture;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface LectureRepository extends JpaRepository<Lecture, Long> {

    @Query("""
            select l.videoId
            from Lecture l
            where l.section.course.id = :courseId and l.videoId is not null and l.deletedAt is null
            """)
    List<String> findVideoIdsByCourseId(@Param("courseId") Long courseId);

    @Query("select l.id from Lecture l where l.section.course.id = :courseId and l.deletedAt is null")
    Set<Long> findIdsByCourseId(@Param("courseId") Long courseId);

    @Query("select s.section.course.id from Lecture s where s.id = :id and s.deletedAt is null")
    Optional<Long> findCourseId(@Param("id") Long id);

    Optional<Lecture> findByIdAndDeletedAtIsNull(Long id);

    @Query(value = """
            select l
            from Lecture l
            left join fetch l.section
            where l.id = :id and l.deletedAt is null
            """)
    Optional<Lecture> findByIdSection(@Param("id") Long id);

    @Query(value = """
            select l
            from Lecture l
            left join fetch l.section s
            where s.id = :sectionId and l.deletedAt is null
            """)
    List<Lecture> findBySectionId(@Param("sectionId") Long sectionId);

    @Query("""
            select new com.backend.elearning.course.internal.LectureTotals(s.course.id, count(l), sum(l.duration))
            from Lecture l
            join l.section s
            where s.course.id in :courseIds and l.deletedAt is null
            group by s.course.id
            """)
    List<LectureTotals> findTotals(@Param("courseIds") Collection<Long> courseIds);
}
