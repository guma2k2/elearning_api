package com.backend.elearning.classroom.service;
import com.backend.elearning.classroom.model.StudentExerciseGetVM;
import com.backend.elearning.classroom.model.StudentExercisePostVM;
import com.backend.elearning.classroom.model.StudentExerciseVM;

import java.util.List;

public interface StudentExerciseService {

    StudentExerciseVM create(StudentExercisePostVM referencePostVM);

    StudentExerciseVM update(StudentExercisePostVM referencePostVM, Long referenceId);

    void delete(Long referenceId);

    StudentExerciseVM getByExerciseId (Long exerciseId);

    List<StudentExerciseGetVM> getListByExerciseId (Long exerciseId);

}
