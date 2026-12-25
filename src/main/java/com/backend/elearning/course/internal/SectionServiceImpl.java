package com.backend.elearning.course.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.util.DateTimeUtils;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.Curriculum;
import com.backend.elearning.course.model.ECurriculumType;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.course.model.LectureOutlineVM;
import com.backend.elearning.course.model.LectureVm;
import com.backend.elearning.course.model.QuestionVM;
import com.backend.elearning.course.model.Quiz;
import com.backend.elearning.course.model.QuizOutlineVM;
import com.backend.elearning.course.model.QuizVM;
import com.backend.elearning.course.model.Section;
import com.backend.elearning.course.model.SectionPostVM;
import com.backend.elearning.course.model.SectionVM;
import com.backend.elearning.course.service.CourseAccess;
import com.backend.elearning.course.service.QuestionService;
import com.backend.elearning.course.service.SectionService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
public class SectionServiceImpl implements SectionService {
    private final SectionRepository sectionRepository;
    private final CourseRepository courseRepository;
    private final QuestionService questionService;

    public SectionServiceImpl(
            SectionRepository sectionRepository, CourseRepository courseRepository, QuestionService questionService) {
        this.sectionRepository = sectionRepository;
        this.courseRepository = courseRepository;
        this.questionService = questionService;
    }

    @Override
    @Transactional
    public SectionVM create(SectionPostVM sectionPostVM) {
        log.info("received sectionPostVM: {}", sectionPostVM);
        Course course = courseRepository
                .findById(sectionPostVM.courseId())
                .orElseThrow(() -> new ApplicationException(ErrorCode.COURSE_NOT_FOUND, sectionPostVM.courseId()));
        CourseAccess.requireOwnerOrAdmin(course);
        Section section = Section.builder()
                .title(sectionPostVM.title())
                .number(sectionPostVM.number())
                .objective(sectionPostVM.objective())
                .course(course)
                .build();
        return SectionVM.fromModel(sectionRepository.save(section), new ArrayList<>());
    }

    @Override
    public SectionVM getById(Long sectionId, String email) {
        Section section = findWithItems(sectionId);
        List<Curriculum> curriculumList = getBySectionAndEmail(section, email);
        return SectionVM.fromModel(section, curriculumList);
    }

    @Override
    @Transactional(readOnly = true)
    public SectionVM getByIdForStaff(Long sectionId) {
        Section section = sectionRepository
                .findByIdReturnCourse(sectionId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.SECTION_NOT_FOUND, sectionId));
        CourseAccess.requireOwnerOrAdmin(section.getCourse());
        return getById(sectionId, null);
    }

    @Override
    public SectionVM getOutlineById(Long sectionId) {
        Section section = findWithItems(sectionId);
        List<Curriculum> items = new ArrayList<>();
        section.getLectures()
                .forEach(lecture -> items.add(
                        new LectureOutlineVM(lecture, convertSecondToFormattedDuration(lecture.getDuration()))));
        section.getQuizzes().forEach(quiz -> items.add(new QuizOutlineVM(quiz)));
        items.sort(Comparator.comparing(Curriculum::getNumber));
        return SectionVM.fromModel(section, items);
    }

    private Section findWithItems(Long sectionId) {
        // Hibernate throws MultipleBagFetchException - cannot simultaneously fetch multiple bags
        // Vlad Mihalcea in his answer!
        // https://stackoverflow.com/questions/4334970/hibernate-throws-multiplebagfetchexception-cannot-simultaneously-fetch-multipl/51055523#51055523
        Section section = sectionRepository
                .findByIdLectures(sectionId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.SECTION_NOT_FOUND, sectionId));
        return sectionRepository
                .findByIdQuizzes(section)
                .orElseThrow(() -> new ApplicationException(ErrorCode.SECTION_NOT_FOUND, sectionId));
    }

    @Override
    @Transactional
    public SectionVM update(SectionPostVM sectionPutVM, Long sectionId) {
        log.info("received sectionPutVM: {}", sectionPutVM);
        Section section = sectionRepository
                .findByIdReturnCourse(sectionId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.SECTION_NOT_FOUND, sectionId));
        CourseAccess.requireOwnerOrAdmin(section.getCourse());
        if (!Objects.equals(sectionPutVM.courseId(), section.getCourse().getId())) {
            throw new ApplicationException(ErrorCode.BAD_REQUEST);
        }
        section.setTitle(sectionPutVM.title());
        section.setNumber(sectionPutVM.number());
        section.setObjective(sectionPutVM.objective());
        sectionRepository.saveAndFlush(section);
        return SectionVM.fromModel(section, new ArrayList<>());
    }

    @Override
    @Transactional
    public void delete(Long sectionId) {
        Section section = sectionRepository
                .findByIdLectures(sectionId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.SECTION_NOT_FOUND, sectionId));
        CourseAccess.requireOwnerOrAdmin(section.getCourse());
        section = sectionRepository.findByIdQuizzes(section).orElseThrow();
        boolean canDelete =
                section.getLectures().isEmpty() && section.getQuizzes().isEmpty();
        if (!canDelete) {
            throw new ApplicationException(ErrorCode.BAD_REQUEST);
        }
        sectionRepository.delete(section);
    }

    @Override
    public Optional<Section> findEntityById(Long id) {
        return sectionRepository.findById(id);
    }

    @Override
    public List<Section> findByCourseId(Long courseId) {
        List<Section> sections = sectionRepository.findSectionWithLecturesByCourseId(courseId);
        sections = sections.stream()
                .map((section -> sectionRepository
                        .findByIdQuizzes(section)
                        .orElseThrow(() -> new ApplicationException(ErrorCode.SECTION_NOT_FOUND, section.getId()))))
                .toList();
        return sections;
    }

    private String convertSecondToFormattedDuration(int totalSeconds) {
        int minutes = totalSeconds / 60;
        int seconds = totalSeconds % 60;
        return String.format("%02d:%02d", minutes, seconds);
    }

    private List<Curriculum> getBySectionAndEmail(Section section, String email) {
        List<Curriculum> curriculumList = new ArrayList<>();
        List<Lecture> lectures = section.getLectures();
        for (Lecture lecture : lectures) {
            LectureVm lectureVm = new LectureVm();
            lectureVm.setId(lecture.getId());
            lectureVm.setType(ECurriculumType.lecture);
            lectureVm.setTitle(lecture.getTitle());
            lectureVm.setVideoId(lecture.getVideoId());
            lectureVm.setLectureDetails(lecture.getLectureDetails());
            lectureVm.setNumber(lecture.getNumber());
            String formatedUpdatedAt = lecture.getUpdatedAt() != null
                    ? DateTimeUtils.convertLocalDateTimeToMonthYearText(lecture.getUpdatedAt())
                    : "";
            lectureVm.setUpdatedAt(formatedUpdatedAt);
            String formattedDuration = convertSecondToFormattedDuration(lecture.getDuration());
            lectureVm.setWatchingSecond(0);
            lectureVm.setFinished(false);
            lectureVm.setDuration(lecture.getDuration());
            lectureVm.setFormattedDuration(formattedDuration);
            curriculumList.add(lectureVm);
        }

        List<Quiz> quizzes = section.getQuizzes();
        for (Quiz quiz : quizzes) {
            QuizVM quizVM = new QuizVM();
            quizVM.setId(quiz.getId());
            quizVM.setTitle(quiz.getTitle());
            quizVM.setNumber(quiz.getNumber());
            quizVM.setDescription(quiz.getDescription());
            quizVM.setType(ECurriculumType.quiz);
            List<QuestionVM> questionVMS = questionService.getByQuizId(quiz.getId());
            quizVM.setQuestions(questionVMS);
            String formatedUpdatedAt = quiz.getUpdatedAt() != null
                    ? DateTimeUtils.convertLocalDateTimeToMonthYearText(quiz.getUpdatedAt())
                    : "";
            quizVM.setUpdatedAt(formatedUpdatedAt);
            quizVM.setFinished(false);
            curriculumList.add(quizVM);
        }
        curriculumList.sort(Comparator.comparing(Curriculum::getNumber));
        return curriculumList;
    }
}
