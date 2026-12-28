package com.backend.elearning.discussion.model;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface StudentAnswerRepo extends JpaRepository<StudentAnswer, Long> {

    @EntityGraph(attributePaths = "student")
    List<StudentAnswer> findByQuestionLectureIdInOrderById(Collection<Long> questionLectureIds);
}
