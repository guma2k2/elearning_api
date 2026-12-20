package com.backend.elearning.classroom.internal;
import com.backend.elearning.classroom.model.Reference;
import com.backend.elearning.classroom.model.ReferencePostVM;
import com.backend.elearning.classroom.model.ReferenceVM;
import com.backend.elearning.classroom.service.ReferenceService;

import com.backend.elearning.classroom.model.Classroom;
import com.backend.elearning.classroom.internal.ClassroomRepository;
import com.backend.elearning.classroom.model.Exercise;
import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
public class ReferenceServiceImpl implements ReferenceService{

    private final ReferenceRepository referenceRepository;

    private final ClassroomRepository classroomRepository;

    public ReferenceServiceImpl(ReferenceRepository referenceRepository, ClassroomRepository classroomRepository) {
        this.referenceRepository = referenceRepository;
        this.classroomRepository = classroomRepository;
    }

    @Override
    public ReferenceVM create(ReferencePostVM referencePostVM) {
        Classroom classroom = classroomRepository.findById(referencePostVM.classroomId()).orElseThrow();
        Reference reference = Reference.builder()
                .description(referencePostVM.description())
                .classroom(classroom)
                .build();

        Reference savedReference = referenceRepository.saveAndFlush(reference);
        return ReferenceVM.fromModel(savedReference);
    }

    @Override
    public ReferenceVM update(ReferencePostVM referencePostVM, Long referenceId) {
        Reference reference = referenceRepository.findById(referenceId).orElseThrow();
        reference.setDescription(referencePostVM.description());
        Reference savedReference = referenceRepository.saveAndFlush(reference);
        return ReferenceVM.fromModel(savedReference);
    }

    @Override
    public void delete(Long referenceId) {
        Reference reference = referenceRepository.findById(referenceId).orElseThrow();
        if (reference.getReferenceFiles().size() > 0) {
            throw new ApplicationException(ErrorCode.REFERENCE_HAS_FILES);
        }
        referenceRepository.deleteById(referenceId);
    }
}
