package com.backend.elearning.classroom.internal;
import com.backend.elearning.classroom.model.ReferenceFile;
import com.backend.elearning.classroom.model.ReferenceFilePostVM;
import com.backend.elearning.classroom.model.ReferenceFileRepo;
import com.backend.elearning.classroom.model.ReferenceFileVM;
import com.backend.elearning.classroom.service.ReferenceFileService;

import com.backend.elearning.classroom.model.Reference;
import com.backend.elearning.classroom.internal.ReferenceRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ReferenceFileServiceImpl implements ReferenceFileService {

    private final ReferenceFileRepo referenceFileRepo;

    private final ReferenceRepository referenceRepository;

    public ReferenceFileServiceImpl(ReferenceFileRepo referenceFileRepo, ReferenceRepository referenceRepository) {
        this.referenceFileRepo = referenceFileRepo;
        this.referenceRepository = referenceRepository;
    }

    @Override
    public ReferenceFileVM create(ReferenceFilePostVM referenceFilePostVM) {
        Reference reference = referenceRepository.findById(referenceFilePostVM.referenceId()).orElseThrow();
        ReferenceFile referenceFile = ReferenceFile.builder()
                .fileName(referenceFilePostVM.fileName())
                .fileUrl(referenceFilePostVM.fileUrl())
                .reference(reference)
                .build();
        ReferenceFile savedReferenceFile = referenceFileRepo.saveAndFlush(referenceFile);
        return ReferenceFileVM.fromModel(savedReferenceFile);
    }

    @Override
    public List<ReferenceFileVM> getByReferenceId(Long referenceId) {
        List<ReferenceFile> referenceFiles = referenceFileRepo.findByReferenceId(referenceId);
        return referenceFiles.stream().map(referenceFile -> ReferenceFileVM.fromModel(referenceFile)).toList();
    }

    @Override
    public void delete(Long referenceFileId) {
        referenceFileRepo.deleteById(referenceFileId);
    }
}
