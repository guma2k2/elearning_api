package com.backend.elearning.classroom.service;
import com.backend.elearning.classroom.model.ReferenceFilePostVM;
import com.backend.elearning.classroom.model.ReferenceFileVM;


import java.util.List;

public interface ReferenceFileService {
    ReferenceFileVM create(ReferenceFilePostVM referenceFilePostVM);
    List<ReferenceFileVM> getByReferenceId(Long referenceId);

    void delete(Long referenceFileId);
}
