package com.backend.elearning.course.internal;

import com.backend.elearning.course.model.Section;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface SectionRepository extends JpaRepository<Section, Long> {

    @Query("select s.course.id from Section s where s.id = :id and s.deletedAt is null")
    Optional<Long> findCourseId(@Param("id") Long id);

    Optional<Section> findByIdAndDeletedAtIsNull(Long id);

    @Query("""
            select s
            from Section s
            join fetch s.course c
            where s.id = :id and s.deletedAt is null
            """)
    Optional<Section> findByIdReturnCourse(@Param("id") Long id);

    @Query(value = """
            select distinct cast(found.id[1] as uuid)
            from section t
            cross join lateral regexp_matches(
                lower(concat_ws(' ', t.title, t.objective)), :pattern, 'g') as found(id)
            where t.deleted_at is null
            """, nativeQuery = true)
    Set<UUID> findMediaIds(@Param("pattern") String pattern);
}
