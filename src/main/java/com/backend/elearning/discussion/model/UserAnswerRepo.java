package com.backend.elearning.discussion.model;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface UserAnswerRepo extends JpaRepository<UserAnswer, Long> {

    @EntityGraph(attributePaths = "user")
    List<UserAnswer> findByQuestionLectureIdInOrderById(Collection<Long> questionLectureIds);
}
