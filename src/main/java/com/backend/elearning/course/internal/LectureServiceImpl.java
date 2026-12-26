package com.backend.elearning.course.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.CourseStatus;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.course.model.LecturePostVM;
import com.backend.elearning.course.model.LectureVm;
import com.backend.elearning.course.model.Section;
import com.backend.elearning.course.service.LectureService;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
public class LectureServiceImpl implements LectureService {

    /** Named in the error when a course has no lecture with a video. */
    static final String LECTURE_VIDEO = "lecture video";

    private final LectureRepository lectureRepository;

    private final SectionRepository sectionRepository;

    private final CourseEdits courseEdits;

    public LectureServiceImpl(
            LectureRepository lectureRepository, SectionRepository sectionRepository, CourseEdits courseEdits) {
        this.lectureRepository = lectureRepository;
        this.sectionRepository = sectionRepository;
        this.courseEdits = courseEdits;
    }

    @Override
    @Transactional
    public LectureVm create(LecturePostVM lecturePostVM) {
        log.info("received lecturePostVM : {}", lecturePostVM);
        courseEdits.startContentEdit(sectionRepository
                .findCourseId(lecturePostVM.sectionId())
                .orElseThrow(() -> new ApplicationException(ErrorCode.SECTION_NOT_FOUND, lecturePostVM.sectionId())));
        Section section = sectionRepository
                .findByIdAndDeletedAtIsNull(lecturePostVM.sectionId())
                .orElseThrow(() -> new ApplicationException(ErrorCode.SECTION_NOT_FOUND, lecturePostVM.sectionId()));
        Lecture lecture = Lecture.builder()
                .title(lecturePostVM.title())
                .number(lecturePostVM.number())
                .videoId(lecturePostVM.video())
                .lectureDetails(lecturePostVM.lectureDetails())
                .duration(lecturePostVM.duration())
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
        Course course = courseEdits.startContentEdit(lectureRepository
                .findCourseId(lectureId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.LECTURE_NOT_FOUND, lectureId)));
        Lecture lecture = lectureRepository
                .findByIdSection(lectureId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.LECTURE_NOT_FOUND, lectureId));
        if (!Objects.equals(lecture.getSection().getId(), lecturePutVM.sectionId())) {
            throw new ApplicationException(ErrorCode.LECTURE_SECTION_MISMATCH, lecturePutVM.sectionId());
        }
        if (lecturePutVM.video() == null || lecturePutVM.video().isBlank()) {
            requireOtherVideo(course, lecture);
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
            Course course = courseEdits.startContentEdit(courseId);
            // Loaded again, because another request may have deleted it before the course was locked.
            lectureRepository.findByIdSection(lectureId).ifPresent(lecture -> {
                requireOtherVideo(course, lecture);
                lecture.setDeletedAt(CourseEdits.now());
            });
        });
    }

    /** A course on sale keeps at least one lecture with a video. Call it before the lecture loses its video. */
    private void requireOtherVideo(Course course, Lecture lecture) {
        if (lecture.getVideoId() == null
                || lecture.getVideoId().isBlank()
                || course.getStatus() != CourseStatus.PUBLISHED) {
            return;
        }
        long videos = lectureRepository.findVideoIdsByCourseId(course.getId()).stream()
                .filter(video -> !video.isBlank())
                .count();
        if (videos == 1) {
            throw new ApplicationException(ErrorCode.COURSE_NOT_READY, course.getId(), LECTURE_VIDEO);
        }
    }

    @Override
    public Optional<Lecture> findEntityById(Long id) {
        return lectureRepository.findByIdAndDeletedAtIsNull(id);
    }

    @Override
    public List<Lecture> findEntitiesBySectionId(Long sectionId) {
        return lectureRepository.findBySectionId(sectionId);
    }
}
