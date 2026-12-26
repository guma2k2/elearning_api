package com.backend.elearning.course.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.common.util.ConvertTitleToSlug;
import com.backend.elearning.course.model.Category;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.CourseAssignPromotion;
import com.backend.elearning.course.model.CourseLearningVm;
import com.backend.elearning.course.model.CourseListGetVM;
import com.backend.elearning.course.model.CoursePostVM;
import com.backend.elearning.course.model.CourseStatus;
import com.backend.elearning.course.model.CourseStatusPostVM;
import com.backend.elearning.course.model.CourseVM;
import com.backend.elearning.course.model.Curriculum;
import com.backend.elearning.course.model.ECurriculumType;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.course.model.Quiz;
import com.backend.elearning.course.model.SectionVM;
import com.backend.elearning.course.model.StaffCourseVM;
import com.backend.elearning.course.service.ContentUseCheck;
import com.backend.elearning.course.service.CourseAccess;
import com.backend.elearning.course.service.CourseService;
import com.backend.elearning.course.service.SectionService;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.User;
import com.backend.elearning.identity.model.UserProfileVM;
import com.backend.elearning.identity.service.UserService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
public class CourseServiceImpl implements CourseService {

    private final CourseRepository courseRepository;
    private final CategoryRepository categoryRepository;
    private final SectionService sectionService;
    private final QuizRepository quizRepository;
    private final LectureRepository lectureRepository;
    private final UserService userService;
    private final CourseEdits courseEdits;
    private final List<ContentUseCheck> contentUseChecks;
    private static final String LECTURE_TYPE = "lecture";
    private static final String QUIZ_TYPE = "quiz";
    private static final String sortBy = "updatedAt";
    /** Students and visitors never see why an admin refused the course. */
    private static final String NO_REASON = "";

    public CourseServiceImpl(
            CourseRepository courseRepository,
            CategoryRepository categoryRepository,
            SectionService sectionService,
            QuizRepository quizRepository,
            LectureRepository lectureRepository,
            UserService userService,
            CourseEdits courseEdits,
            List<ContentUseCheck> contentUseChecks) {
        this.courseRepository = courseRepository;
        this.categoryRepository = categoryRepository;
        this.sectionService = sectionService;
        this.quizRepository = quizRepository;
        this.lectureRepository = lectureRepository;
        this.userService = userService;
        this.courseEdits = courseEdits;
        this.contentUseChecks = contentUseChecks;
    }

    @Override
    public PageResponse<StaffCourseVM> getPageableCourses(
            int pageNum, int pageSize, String keyword, CourseStatus status, boolean editedSinceReview) {
        log.info(
                "received pageNum: {}, pageSize: {}, keyword: {}, status: {}, editedSinceReview: {}",
                pageNum,
                pageSize,
                keyword,
                status,
                editedSinceReview);
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        Sort sort = Sort.by(sortBy);
        sort.descending();
        if (email != null) {
            log.info("email from token: {}", email);
            User user = userService
                    .findEntityByEmail(email)
                    .orElseThrow(() -> new ApplicationException(ErrorCode.USER_NOT_FOUND));
            if (user.getRole().equals(ERole.ROLE_ADMIN)) {
                email = null;
            }
        }
        List<StaffCourseVM> courseVMS = new ArrayList<>();
        Pageable pageable = PageRequest.of(pageNum, pageSize, sort);
        Page<Course> coursePage = null;
        if (status != null) {
            coursePage =
                    courseRepository.findAllCustomByRoleAndStatus(pageable, email, keyword, status, editedSinceReview);
        } else {
            coursePage = courseRepository.findAllCustomByRole(pageable, email, keyword, editedSinceReview);
        }
        List<Course> courses = coursePage.getContent();
        for (Course course : courses) {
            courseVMS.add(toStaffSummary(course));
        }
        return new PageResponse<>(
                pageNum, pageSize, coursePage.getTotalPages(), coursePage.getTotalElements(), courseVMS);
    }

    @Override
    @CacheEvict(
            cacheNames = {CourseCacheConfig.COURSE_SEARCH, CourseCacheConfig.COURSES_BY_CATEGORY},
            allEntries = true)
    public StaffCourseVM create(CoursePostVM coursePostVM) {
        log.info("received coursePostVM: {}", coursePostVM);
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        if (courseRepository.countExistByTitle(coursePostVM.title(), null) > 0) {
            throw new ApplicationException(ErrorCode.COURSE_TITLE_DUPLICATED);
        }
        Category category = categoryRepository
                .findById(coursePostVM.categoryId())
                .orElseThrow(() -> new ApplicationException(ErrorCode.CATEGORY_NOT_FOUND, coursePostVM.categoryId()));
        User user = userService.getByEmail(email);
        String slug = ConvertTitleToSlug.convertTitleToSlug(coursePostVM.title());
        Course course = Course.builder()
                .title(coursePostVM.title())
                .category(category)
                .user(user)
                .free(coursePostVM.free())
                .price(coursePostVM.free() ? null : coursePostVM.price())
                .status(CourseStatus.UNPUBLISHED)
                .slug(slug)
                .contentUpdatedAt(CourseEdits.now())
                .build();
        return toStaffSummary(courseRepository.save(course));
    }

    @Override
    @CacheEvict(
            cacheNames = {CourseCacheConfig.COURSE_SEARCH, CourseCacheConfig.COURSES_BY_CATEGORY},
            allEntries = true)
    @Transactional
    public StaffCourseVM update(CoursePostVM coursePutVM, Long courseId) {
        log.info("received coursePutVM: {}", coursePutVM);
        Course oldCourse = courseEdits.startCourseEdit(courseId);

        if (courseRepository.countExistByTitle(coursePutVM.title(), courseId) > 0) {
            throw new ApplicationException(ErrorCode.COURSE_TITLE_DUPLICATED);
        }
        if (!Objects.equals(oldCourse.getCategory().getId(), coursePutVM.categoryId())) {
            Category category = categoryRepository
                    .findById(coursePutVM.categoryId())
                    .orElseThrow(
                            () -> new ApplicationException(ErrorCode.CATEGORY_NOT_FOUND, coursePutVM.categoryId()));
            oldCourse.setCategory(category);
        }

        oldCourse.setTitle(coursePutVM.title());
        oldCourse.setHeadline(coursePutVM.headline());
        oldCourse.setObjectives(coursePutVM.objectives());
        oldCourse.setRequirements(coursePutVM.requirements());
        oldCourse.setDescription(coursePutVM.description());
        oldCourse.setTargetAudiences(coursePutVM.targetAudiences());
        oldCourse.setFree(coursePutVM.free());
        oldCourse.setPrice(coursePutVM.free() ? null : coursePutVM.price());
        oldCourse.setContentUpdatedAt(CourseEdits.now());
        if (!Objects.equals(coursePutVM.image(), "")) {
            oldCourse.setImageId(coursePutVM.image());
        }
        if (coursePutVM.level() != null) {
            oldCourse.setLevel(coursePutVM.level());
        }
        return toStaffSummary(courseRepository.save(oldCourse));
    }

    private static StaffCourseVM toStaffSummary(Course course) {
        return StaffCourseVM.fromModel(
                course,
                CourseVM.fromModel(course, new ArrayList<>(), 0, 0.0, 0, "", null, false, 0L, visibleReason(course)));
    }

    private static String visibleReason(Course course) {
        return course.getReasonRefused() != null ? course.getReasonRefused() : NO_REASON;
    }

    @Override
    public CourseVM getCourseById(Long id) {
        Course course = findCourse(id);
        if (course.getStatus() != CourseStatus.PUBLISHED) {
            throw new ApplicationException(ErrorCode.COURSE_NOT_FOUND, id);
        }
        return toDetail(course, sectionService::getOutlineById, NO_REASON);
    }

    @Override
    public StaffCourseVM getCourseByIdForStaff(Long id) {
        Course course = findCourse(id);
        CourseAccess.requireOwnerOrAdmin(course);
        CourseVM courseVM =
                toDetail(course, sectionId -> sectionService.getById(sectionId, null), visibleReason(course));
        return StaffCourseVM.fromModel(course, courseVM);
    }

    private Course findCourse(Long id) {
        return courseRepository
                .findByIdReturnSections(id)
                .orElseThrow(() -> new ApplicationException(ErrorCode.COURSE_NOT_FOUND, id));
    }

    private CourseVM toDetail(Course course, Function<Long, SectionVM> loadSection, String reason) {
        Long courseId = course.getId();
        int ratingCount = 0;
        double roundedAverageRating = 0.0;

        AtomicInteger totalCurriculumCourse = new AtomicInteger();
        AtomicInteger totalDurationCourse = new AtomicInteger();
        course.getSections().forEach(section -> {
            Long sectionId = section.getId();
            List<Lecture> lectures = lectureRepository.findBySectionId(sectionId);
            int totalSeconds =
                    lectures.stream().mapToInt(lecture -> lecture.getDuration()).sum();
            totalDurationCourse.addAndGet(totalSeconds);
        });
        String formattedHours = convertSeconds(totalDurationCourse.get());

        List<SectionVM> sections = new ArrayList<>(course.getSections().stream()
                .map(section -> loadSection.apply(section.getId()))
                .toList());

        sections.forEach(sectionVM -> {
            int countCurriculumPerSection = sectionVM.curriculums().size();
            totalCurriculumCourse.addAndGet(countCurriculumPerSection);
        });
        sections.sort(Comparator.comparing(SectionVM::number));

        Long userId = course.getUser().getId();
        UserProfileVM userProfileVM = userService.getById(userId);

        boolean learning = false;

        Long discountedPrice = course.isFree() ? null : course.getPrice();

        return CourseVM.fromModel(
                course,
                sections,
                ratingCount,
                roundedAverageRating,
                totalCurriculumCourse.get(),
                formattedHours,
                userProfileVM,
                learning,
                discountedPrice,
                reason);
    }

    @Override
    public CourseLearningVm getCourseBySlug(String slug) {
        log.info("Received slug: {}", slug);
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        Course course = courseRepository
                .findBySlugReturnSections(slug)
                .orElseThrow(() -> new ApplicationException(ErrorCode.COURSE_NOT_FOUND, slug));

        AtomicInteger totalCurriculumCourse = new AtomicInteger();
        List<SectionVM> sections = new ArrayList<>(course.getSections().stream()
                .map(section -> sectionService.getById(section.getId(), email))
                .toList());
        sections.forEach(sectionVM -> {
            int countCurriculumPerSection = sectionVM.curriculums().size();
            totalCurriculumCourse.addAndGet(countCurriculumPerSection);
        });
        sections.sort(Comparator.comparing(SectionVM::number));

        CourseVM courseVM = CourseVM.fromModel(
                course, sections, 0, 0.0, totalCurriculumCourse.get(), "", null, true, 0L, NO_REASON);

        return sections.stream()
                .filter(section -> !section.curriculums().isEmpty())
                .findFirst()
                .map(section -> {
                    Curriculum first = section.curriculums().getFirst();
                    String type = first.getType() == ECurriculumType.lecture ? LECTURE_TYPE : QUIZ_TYPE;
                    return new CourseLearningVm(courseVM, section.id(), first.getId(), 0, type);
                })
                .orElseGet(() -> new CourseLearningVm(courseVM, null, null, 0, null));
    }

    @Override
    public List<CourseListGetVM> getByUserId(Long userId) {
        log.info("received userId: {}", userId);
        List<Course> courses = courseRepository.findByUserIdReturnSections(userId);
        List<CourseListGetVM> courseListGetVMS = courses.stream()
                .map(course -> getCourseListGetVMById(course.getId()))
                .toList();
        return courseListGetVMS;
    }

    @Override
    @Cacheable(cacheNames = CourseCacheConfig.COURSE_SEARCH, condition = "#title == null || #title.isBlank()")
    public PageResponse<CourseListGetVM> getCoursesByMultiQuery(
            int pageNum,
            int pageSize,
            String title,
            Float rating,
            List<String> level,
            List<Boolean> free,
            String categoryName) {
        log.info(
                "received pageNum: {}, pageSize: {}, title: {}, rating: {}, level: {}, free: {}, categoryName: {}",
                pageNum,
                pageSize,
                title,
                rating,
                level,
                free,
                categoryName);
        Pageable pageable = PageRequest.of(pageNum, pageSize);
        Page<Course> coursePage =
                courseRepository.findByMultiQueryWithKeyword(pageable, title, rating, level, free, categoryName);
        List<Course> courses = coursePage.getContent();
        List<CourseListGetVM> courseListGetVMS = courses.stream()
                .map(course -> getCourseListGetVMById(course.getId()))
                .toList();
        return new PageResponse<>(
                pageNum, pageSize, coursePage.getTotalPages(), coursePage.getTotalElements(), courseListGetVMS);
    }

    @Override
    @CacheEvict(
            cacheNames = {CourseCacheConfig.COURSE_SEARCH, CourseCacheConfig.COURSES_BY_CATEGORY},
            allEntries = true)
    @Transactional
    public void delete(Long id) {
        log.info("received courseId: {}", id);
        Course course = courseEdits.startCourseEdit(id);
        if (course.getSections().size() > 0) {
            throw new ApplicationException(ErrorCode.COURSE_HAS_SECTIONS, id);
        }
        contentUseChecks.forEach(check -> check.requireCourseUnused(id));
        courseRepository.delete(course);
    }

    @Override
    @CacheEvict(
            cacheNames = {CourseCacheConfig.COURSE_SEARCH, CourseCacheConfig.COURSES_BY_CATEGORY},
            allEntries = true)
    @Transactional
    public void updateStatusCourse(CourseStatusPostVM courseStatusPostVM, Long courseId) {
        log.info("received status: {}, courseId: {}", courseStatusPostVM, courseId);
        Course course = courseEdits.lock(courseId);
        CourseStatus newStatus = courseStatusPostVM.status();
        if (course.getStatus() == CourseStatus.UNPUBLISHED || newStatus == CourseStatus.UNDER_REVIEW) {
            throw invalidStatus(course, newStatus);
        }
        if (newStatus == CourseStatus.PUBLISHED) {
            if (!Objects.equals(course.getContentUpdatedAt(), courseStatusPostVM.contentUpdatedAt())) {
                throw new ApplicationException(ErrorCode.COURSE_CONTENT_CHANGED, courseId);
            }
            course.setReasonRefused(null);
            course.setReviewedAt(CourseEdits.now());
        } else {
            course.setReasonRefused(courseStatusPostVM.reason());
        }
        course.setStatus(newStatus);
    }

    @Override
    @CacheEvict(
            cacheNames = {CourseCacheConfig.COURSE_SEARCH, CourseCacheConfig.COURSES_BY_CATEGORY},
            allEntries = true)
    @Transactional
    public void submit(Long courseId) {
        log.info("received courseId: {}", courseId);
        Course course = courseEdits.lock(courseId);
        CourseAccess.requireOwnerOrAdmin(course);
        if (course.getStatus() != CourseStatus.UNPUBLISHED) {
            throw invalidStatus(course, CourseStatus.UNDER_REVIEW);
        }
        requireReady(course);
        course.setStatus(CourseStatus.UNDER_REVIEW);
    }

    @Override
    @CacheEvict(
            cacheNames = {CourseCacheConfig.COURSE_SEARCH, CourseCacheConfig.COURSES_BY_CATEGORY},
            allEntries = true)
    @Transactional
    public void unpublish(Long courseId) {
        log.info("received courseId: {}", courseId);
        Course course = courseEdits.lock(courseId);
        CourseAccess.requireOwner(course);
        if (course.getStatus() == CourseStatus.UNPUBLISHED) {
            throw invalidStatus(course, CourseStatus.UNPUBLISHED);
        }
        course.setStatus(CourseStatus.UNPUBLISHED);
    }

    private static ApplicationException invalidStatus(Course course, CourseStatus newStatus) {
        return new ApplicationException(ErrorCode.INVALID_COURSE_STATUS, course.getId(), course.getStatus(), newStatus);
    }

    private void requireReady(Course course) {
        List<String> missing = new ArrayList<>();
        if (course.getImageId() == null || course.getImageId().isBlank()) {
            missing.add("image");
        }
        if (course.getDescription() == null || course.getDescription().isBlank()) {
            missing.add("description");
        }
        if (!Course.isPriceValid(course.isFree(), course.getPrice())) {
            missing.add("price");
        }
        if (lectureRepository.findVideoIdsByCourseId(course.getId()).stream().allMatch(String::isBlank)) {
            missing.add("lecture video");
        }
        if (!missing.isEmpty()) {
            throw new ApplicationException(ErrorCode.COURSE_NOT_READY, course.getId(), String.join(", ", missing));
        }
    }

    @Override
    public List<CourseAssignPromotion> getByPromotionId(Long promotionId) {
        List<Course> courses = courseRepository.findCoursesNotInPromotionToday(promotionId);
        return courses.stream()
                .map(course -> CourseAssignPromotion.fromModel(course, false))
                .toList();
    }

    @Override
    @Cacheable(CourseCacheConfig.COURSES_BY_CATEGORY)
    public List<CourseListGetVM> getCoursesByCategory(String categoryName, int pageNum, int pageSize) {
        Pageable pageable = PageRequest.of(pageNum, pageSize);
        Page<Course> coursePage =
                courseRepository.findByMultiQueryWithKeyword(pageable, null, null, null, null, categoryName);
        List<Course> courses = coursePage.getContent();
        List<CourseListGetVM> courseListGetVMS = courses.stream()
                .map(course -> getCourseListGetVMById(course.getId()))
                .toList();
        return courseListGetVMS;
    }

    @Override
    public List<String> getSuggestion(String keyword) {
        Pageable pageable = PageRequest.of(0, 6);
        List<String> suggestions = courseRepository.getSuggestionCourse(keyword, pageable).stream()
                .map(course -> course.getTitle())
                .toList();
        return suggestions;
    }

    @Override
    public CourseListGetVM getCourseListGetVMById(Long id) {
        log.info("received id: {}", id);
        Course course = courseRepository
                .findByIdReturnSections(id)
                .orElseThrow(() -> new ApplicationException(ErrorCode.COURSE_NOT_FOUND, id));
        Long courseId = course.getId();
        int ratingCount = 0;
        double roundedAverageRating = 0.0;

        // get totalCurriculum, total duration of course by section
        AtomicInteger totalCurriculumCourse = new AtomicInteger();
        AtomicInteger totalDurationCourse = new AtomicInteger();

        course.getSections().forEach(section -> {
            Long sectionId = section.getId();
            List<Lecture> lectures = lectureRepository.findBySectionId(sectionId);
            List<Quiz> quizzes = quizRepository.findBySectionId(sectionId);
            totalCurriculumCourse.addAndGet(lectures.size());
            totalCurriculumCourse.addAndGet(quizzes.size());
            int totalSeconds =
                    lectures.stream().mapToInt(lecture -> lecture.getDuration()).sum();
            totalDurationCourse.addAndGet(totalSeconds);
        });
        String formattedHours = convertSeconds(totalDurationCourse.get());

        Long discountedPrice = course.isFree() ? null : course.getPrice();

        return CourseListGetVM.fromModel(
                course,
                formattedHours,
                totalCurriculumCourse.get(),
                roundedAverageRating,
                ratingCount,
                discountedPrice);
    }

    private String convertSeconds(int seconds) {
        if (seconds < 3600) {
            int minutes = seconds / 60;
            int remainingSeconds = seconds % 60;
            return minutes + " phút " + remainingSeconds + " giây";
        } else {
            int hours = seconds / 3600;
            int minutes = (seconds % 3600) / 60;
            return hours + " giờ " + minutes + " phút";
        }
    }

    @Override
    public Course getCourseOnSale(Long id) {
        return courseRepository
                .findById(id)
                .filter(course -> course.getStatus() == CourseStatus.PUBLISHED)
                .orElseThrow(() -> new ApplicationException(ErrorCode.COURSE_NOT_FOUND, id));
    }

    @Override
    public Optional<Course> findEntityById(Long id) {
        return courseRepository.findById(id);
    }

    @Override
    public Optional<Course> findEntityByIdWithSections(Long id) {
        return courseRepository.findByIdReturnSections(id);
    }

    @Override
    public Optional<Course> findEntityBySlugWithSections(String slug) {
        return courseRepository.findBySlugReturnSections(slug);
    }

    @Override
    public List<Course> findEntitiesByUserId(Long userId) {
        return courseRepository.findByUserIdReturnSections(userId);
    }

    @Override
    public long findTotalCourses(String email) {
        return courseRepository.findTotalCourses(email);
    }

    @Override
    @CacheEvict(
            cacheNames = {CourseCacheConfig.COURSE_SEARCH, CourseCacheConfig.COURSES_BY_CATEGORY},
            allEntries = true)
    public void deleteEntity(Course course) {
        courseRepository.delete(course);
    }
}
