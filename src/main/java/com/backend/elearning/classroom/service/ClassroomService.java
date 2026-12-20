package com.backend.elearning.classroom.service;
import com.backend.elearning.classroom.model.Classroom;
import com.backend.elearning.classroom.model.ClassroomGetVM;
import com.backend.elearning.classroom.model.ClassroomPostVM;
import com.backend.elearning.classroom.model.ClassroomVM;

import java.util.List;

public interface ClassroomService {

    ClassroomVM create(ClassroomPostVM classroomPostVM);

    ClassroomVM update(ClassroomPostVM classroomPostVM, Long classroomId);
    List<ClassroomVM> getByCourseId(Long courseId);

    ClassroomGetVM getById(Long id);
}
