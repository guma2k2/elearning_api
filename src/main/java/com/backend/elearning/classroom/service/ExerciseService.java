package com.backend.elearning.classroom.service;
import com.backend.elearning.classroom.model.ExerciseDetailVM;
import com.backend.elearning.classroom.model.ExercisePostVM;
import com.backend.elearning.classroom.model.ExerciseVM;

public interface ExerciseService {

    ExerciseVM create(ExercisePostVM referencePostVM);

    ExerciseVM update(ExercisePostVM referencePostVM, Long referenceId);

    void delete(Long referenceId);

    ExerciseDetailVM getById(Long id);

}
