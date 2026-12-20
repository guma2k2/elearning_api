package com.backend.elearning.classroom.service;
import com.backend.elearning.classroom.model.ReferencePostVM;
import com.backend.elearning.classroom.model.ReferenceVM;

public interface ReferenceService {

    ReferenceVM create(ReferencePostVM referencePostVM);

    ReferenceVM update(ReferencePostVM referencePostVM, Long referenceId);

    void delete(Long referenceId);

}
