package com.backend.elearning.course.internal;
import com.backend.elearning.course.model.Lecture;
import java.util.List;
import java.util.Optional;
import com.backend.elearning.course.model.LecturePostVM;
import com.backend.elearning.course.model.LectureVm;
import com.backend.elearning.course.service.LectureService;
import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;

import com.backend.elearning.course.model.Curriculum;
import com.backend.elearning.course.model.Section;
import com.backend.elearning.course.internal.SectionRepository;
import com.backend.elearning.common.constant.Constants;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Objects;

@Service
@Slf4j
public class LectureServiceImpl implements LectureService {

    private final LectureRepository lectureRepository;

    private final SectionRepository sectionRepository;

    public LectureServiceImpl(LectureRepository lectureRepository, SectionRepository sectionRepository) {
        this.lectureRepository = lectureRepository;
        this.sectionRepository = sectionRepository;
    }


    @Override
    public LectureVm create(LecturePostVM lecturePostVM) {
        log.info("received lecturePostVM : {}", lecturePostVM);
        Section section = sectionRepository.findById(lecturePostVM.sectionId()).orElseThrow(() ->
                new ApplicationException(ErrorCode.SECTION_NOT_FOUND, lecturePostVM.sectionId()));
        Lecture lecture = Lecture.builder()
                .title(lecturePostVM.title())
                .number(lecturePostVM.number())
                .section(section)
                .build();
        Lecture savedLecture = lectureRepository.save(lecture);
        LectureVm lectureVm = new LectureVm(savedLecture);
        return lectureVm;
    }

    @Override
    public LectureVm update(LecturePostVM lecturePutVM, Long lectureId) {
        log.info("received lecturePutVM : {}", lecturePutVM);
        Lecture lecture = lectureRepository.findByIdSection(lectureId).orElseThrow(() ->
                new ApplicationException(ErrorCode.LECTURE_NOT_FOUND, lectureId));
        if (!Objects.equals(lecture.getSection().getId(), lecturePutVM.sectionId())) {
            throw new ApplicationException(ErrorCode.LECTURE_SECTION_MISMATCH, lecturePutVM.sectionId());
        }
        lecture.setTitle(lecturePutVM.title());
        lecture.setNumber(lecturePutVM.number());
        lecture.setVideoId(lecturePutVM.video());
        lecture.setLectureDetails(lecturePutVM.lectureDetails());
        lecture.setDuration(lecturePutVM.duration());
        Lecture savedLecture = lectureRepository.saveAndFlush(lecture);
        LectureVm lectureVm = new LectureVm(savedLecture);
        return lectureVm;
    }

    @Override
    @Transactional
    public void delete(Long lectureId) {
        lectureRepository.deleteById(lectureId);
    }

    @Override
    public Optional<Lecture> findEntityById(Long id) {
        return lectureRepository.findById(id);
    }

    @Override
    public List<Lecture> findEntitiesBySectionId(Long sectionId) {
        return lectureRepository.findBySectionId(sectionId);
    }
}
