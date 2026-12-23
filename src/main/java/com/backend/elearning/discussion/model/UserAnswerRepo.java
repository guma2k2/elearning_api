package com.backend.elearning.discussion.model;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface UserAnswerRepo extends JpaRepository<UserAnswer, Long> {

    @Query("""
        select ua
        from UserAnswer ua
        join ua.questionLecture q
        where q.id = :questionLectureId
""")
    List<UserAnswer> getByQuestionLectureId(@Param("questionLectureId") Long questionLectureId);
}
