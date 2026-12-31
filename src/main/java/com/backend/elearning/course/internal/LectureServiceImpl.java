package com.backend.elearning.course.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.language.Phrase;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.CourseStatus;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.course.model.LecturePostVM;
import com.backend.elearning.course.model.LectureVm;
import com.backend.elearning.course.model.Section;
import com.backend.elearning.course.service.EnrollmentLookup;
import com.backend.elearning.course.service.LectureService;
import com.backend.elearning.media.model.StoredMedia;
import com.backend.elearning.media.model.VideoLinkVM;
import com.backend.elearning.media.service.VideoService;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
public class LectureServiceImpl implements LectureService {

    /** Named in the error when a course has no lecture with a video. */
    static final Phrase LECTURE_VIDEO = Phrase.of("phrase.course.lecture_video", "lecture video");

    private final LectureRepository lectureRepository;

    private final SectionRepository sectionRepository;

    private final CourseEdits courseEdits;

    private final VideoService videoService;

    private final EnrollmentLookup enrollmentLookup;

    public LectureServiceImpl(
            LectureRepository lectureRepository,
            SectionRepository sectionRepository,
            CourseEdits courseEdits,
            VideoService videoService,
            EnrollmentLookup enrollmentLookup) {
        this.lectureRepository = lectureRepository;
        this.sectionRepository = sectionRepository;
        this.courseEdits = courseEdits;
        this.videoService = videoService;
        this.enrollmentLookup = enrollmentLookup;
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
                .video(findNewVideo(lecturePostVM))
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
        if (lecturePutVM.video() == null) {
            requireOtherVideo(course, lecture);
        }
        lecture.setTitle(lecturePutVM.title());
        lecture.setNumber(lecturePutVM.number());
        // An unchanged video is not checked, because an admin may have added it.
        if (!Objects.equals(lecture.getVideoId(), lecturePutVM.video())) {
            lecture.setVideo(findNewVideo(lecturePutVM));
        }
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

    private @Nullable StoredMedia findNewVideo(LecturePostVM lecture) {
        return lecture.video() == null ? null : videoService.useInLecture(lecture.video());
    }

    /** A course on sale keeps at least one lecture with a video. Call it before the lecture loses its video. */
    private void requireOtherVideo(Course course, Lecture lecture) {
        if (lecture.getVideo() == null || course.getStatus() != CourseStatus.PUBLISHED) {
            return;
        }
        if (lectureRepository.countWithVideo(course.getId()) == 1) {
            throw new ApplicationException(ErrorCode.COURSE_NOT_READY, course.getId(), LECTURE_VIDEO);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public VideoLinkVM createWatchLink(Long lectureId) {
        Lecture lecture = lectureRepository
                .findByIdWithCourse(lectureId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.LECTURE_NOT_FOUND, lectureId));
        enrollmentLookup.requireCourseAccess(lecture.getSection().getCourse());
        if (lecture.getVideo() == null) {
            throw new ApplicationException(ErrorCode.LECTURE_HAS_NO_VIDEO, lectureId);
        }
        return videoService.createWatchLink(lecture.getVideoId());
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
