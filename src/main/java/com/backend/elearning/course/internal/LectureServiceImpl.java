package com.backend.elearning.course.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.course.model.LecturePostVM;
import com.backend.elearning.course.model.LectureVm;
import com.backend.elearning.course.model.Section;
import com.backend.elearning.course.service.ContentUseCheck;
import com.backend.elearning.course.service.LectureService;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
public class LectureServiceImpl implements LectureService {

    private final LectureRepository lectureRepository;

    private final SectionRepository sectionRepository;

    private final CourseEdits courseEdits;

    private final List<ContentUseCheck> contentUseChecks;

    public LectureServiceImpl(
            LectureRepository lectureRepository,
            SectionRepository sectionRepository,
            CourseEdits courseEdits,
            List<ContentUseCheck> contentUseChecks) {
        this.lectureRepository = lectureRepository;
        this.sectionRepository = sectionRepository;
        this.courseEdits = courseEdits;
        this.contentUseChecks = contentUseChecks;
    }

    @Override
    @Transactional
    public LectureVm create(LecturePostVM lecturePostVM) {
        log.info("received lecturePostVM : {}", lecturePostVM);
        courseEdits.startContentEdit(sectionRepository
                .findCourseId(lecturePostVM.sectionId())
                .orElseThrow(() -> new ApplicationException(ErrorCode.SECTION_NOT_FOUND, lecturePostVM.sectionId())));
        Section section = sectionRepository
                .findById(lecturePostVM.sectionId())
                .orElseThrow(() -> new ApplicationException(ErrorCode.SECTION_NOT_FOUND, lecturePostVM.sectionId()));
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
    @Transactional
    public LectureVm update(LecturePostVM lecturePutVM, Long lectureId) {
        log.info("received lecturePutVM : {}", lecturePutVM);
        courseEdits.startContentEdit(lectureRepository
                .findCourseId(lectureId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.LECTURE_NOT_FOUND, lectureId)));
        Lecture lecture = lectureRepository
                .findByIdSection(lectureId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.LECTURE_NOT_FOUND, lectureId));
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
        lectureRepository.findCourseId(lectureId).ifPresent(courseId -> {
            courseEdits.startContentEdit(courseId);
            contentUseChecks.forEach(check -> check.requireLectureUnused(lectureId));
            try {
                lectureRepository.deleteById(lectureId);
                lectureRepository.flush();
            } catch (DataIntegrityViolationException _) {
                // A student used the lecture after the check.
                throw new ApplicationException(ErrorCode.LECTURE_IN_USE, lectureId);
            }
        });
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
