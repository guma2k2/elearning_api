package com.backend.elearning.learning.service;

import com.backend.elearning.learning.model.NotePostVM;
import com.backend.elearning.learning.model.NoteVM;
import java.util.List;

public interface NoteService {
    NoteVM create(NotePostVM notePostVM);

    NoteVM update(NotePostVM notePostVM);

    void delete(Long noteId);

    List<NoteVM> getBySectionStudent(Long sectionId);

    List<NoteVM> getAllByCourse(Long courseId);
}
