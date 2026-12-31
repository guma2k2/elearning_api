package com.backend.elearning.discussion.model;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface UserAnswerRepo extends JpaRepository<UserAnswer, Long> {

    @EntityGraph(attributePaths = "user")
    List<UserAnswer> findByQuestionLectureIdInOrderById(Collection<Long> questionLectureIds);

    @Query(value = """
            select distinct cast(found.id[1] as uuid)
            from user_answer t
            cross join lateral regexp_matches(
                lower(concat_ws(' ', t.content)), :pattern, 'g') as found(id)
            """, nativeQuery = true)
    Set<UUID> findMediaIds(@Param("pattern") String pattern);
}
