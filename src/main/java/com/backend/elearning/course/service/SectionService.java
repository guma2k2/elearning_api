package com.backend.elearning.course.service;
import com.backend.elearning.course.model.Section;
import com.backend.elearning.course.model.SectionPostVM;
import com.backend.elearning.course.model.SectionVM;

import java.util.List;

public interface SectionService {
    SectionVM create(SectionPostVM sectionPostVM);
    SectionVM getById(Long sectionId, String email);

    SectionVM update(SectionPostVM sectionPutVM, Long sectionId);
    void delete (Long sectionId);

    List<Section> findByCourseId(Long courseId);

}
