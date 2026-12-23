package com.backend.elearning.course.service;

import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.course.model.LecturePostVM;
import com.backend.elearning.course.model.LectureVm;
import java.util.List;
import java.util.Optional;

public interface LectureService {
    LectureVm create(LecturePostVM lecturePostVM);

    LectureVm update(LecturePostVM lecturePutVM, Long lectureId);

    void delete(Long lectureId);

    Optional<Lecture> findEntityById(Long id);

    List<Lecture> findEntitiesBySectionId(Long sectionId);
}
