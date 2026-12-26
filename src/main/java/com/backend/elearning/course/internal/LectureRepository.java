package com.backend.elearning.course.internal;

import com.backend.elearning.course.model.Lecture;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface LectureRepository extends JpaRepository<Lecture, Long> {

    @Query("select l.videoId from Lecture l where l.section.course.id = :courseId and l.videoId is not null")
    List<String> findVideoIdsByCourseId(@Param("courseId") Long courseId);

    @Query("select s.section.course.id from Lecture s where s.id = :id")
    Optional<Long> findCourseId(@Param("id") Long id);

    @Query(value = """
            select l
            from Lecture l
            left join fetch l.section
            where l.id = :id
            """)
    Optional<Lecture> findByIdSection(@Param("id") Long id);

    @Query(value = """
            select l
            from Lecture l
            left join fetch l.section s
            where s.id = :sectionId
            """)
    List<Lecture> findBySectionId(@Param("sectionId") Long sectionId);
}
