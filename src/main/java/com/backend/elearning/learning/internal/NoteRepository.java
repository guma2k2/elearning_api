package com.backend.elearning.learning.internal;

import com.backend.elearning.learning.model.Note;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface NoteRepository extends JpaRepository<Note, Long> {

    @Query("""
        select n
        from Note n
        join fetch n.lecture l
        join fetch l.section s
        join n.student st
        where s.id = :sectionId and st.email = :email
        order by s.number, s.id, l.number, l.id, n.time, n.id
    """)
    List<Note> findBySection(@Param("sectionId") Long sectionId, @Param("email") String email);

    @Query("""
        select n
        from Note n
        join fetch n.lecture l
        join n.student st
        join fetch l.section s
        join fetch s.course c
        where c.id = :courseId and st.email = :email
        order by s.number, s.id, l.number, l.id, n.time, n.id
    """)
    List<Note> findByCourse(@Param("courseId") Long courseId, @Param("email") String email);

    @Query("""
        select n
        from Note n
        join fetch n.lecture l
        where n.id = :noteId
    """)
    Optional<Note> findByIdCustom(@Param("noteId") Long noteId);

    @Query(value = """
            select distinct cast(found.id[1] as uuid)
            from note t
            cross join lateral regexp_matches(
                lower(concat_ws(' ', t.content)), :pattern, 'g') as found(id)
            """, nativeQuery = true)
    Set<UUID> findMediaIds(@Param("pattern") String pattern);
}
