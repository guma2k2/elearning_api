package com.backend.elearning.classroom.service;
import com.backend.elearning.classroom.model.ExerciseFilePostVM;
import com.backend.elearning.classroom.model.ExerciseFileVM;


import com.backend.elearning.classroom.model.ReferenceFilePostVM;
import com.backend.elearning.classroom.model.ReferenceFileVM;

import java.util.List;

public interface ExerciseFileService {
    ExerciseFileVM create(ExerciseFilePostVM exerciseFilePostVM);

    ExerciseFileVM update(ExerciseFilePostVM exerciseFilePostVM, Long id);
    List<ExerciseFileVM> getByExerciseId(Long exerciseId);

    void delete(Long exerciseFileId);
}
