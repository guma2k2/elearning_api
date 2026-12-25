package com.backend.elearning.course.service;

import com.backend.elearning.course.model.Section;
import com.backend.elearning.course.model.SectionPostVM;
import com.backend.elearning.course.model.SectionVM;
import java.util.List;
import java.util.Optional;

public interface SectionService {
    SectionVM create(SectionPostVM sectionPostVM);

    /** Full content without an access check. The caller must have checked access to the course. */
    SectionVM getById(Long sectionId, String email);

    /** Full content, for the owner of the course and admins. */
    SectionVM getByIdForStaff(Long sectionId);

    /** The section and its items without any protected content. */
    SectionVM getOutlineById(Long sectionId);

    SectionVM update(SectionPostVM sectionPutVM, Long sectionId);

    void delete(Long sectionId);

    Optional<Section> findEntityById(Long id);

    List<Section> findByCourseId(Long courseId);
}
