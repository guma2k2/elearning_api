package com.backend.elearning.course.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.common.util.ConvertTitleToSlug;
import com.backend.elearning.common.util.Discounts;
import com.backend.elearning.course.api.CourseReviewResult;
import com.backend.elearning.course.api.CourseReviewedEvent;
import com.backend.elearning.course.model.Category;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.CourseLearningVm;
import com.backend.elearning.course.model.CourseListGetVM;
import com.backend.elearning.course.model.CoursePostVM;
import com.backend.elearning.course.model.CourseStatus;
import com.backend.elearning.course.model.CourseStatusPostVM;
import com.backend.elearning.course.model.CourseVM;
import com.backend.elearning.course.model.Curriculum;
import com.backend.elearning.course.model.ECurriculumType;
import com.backend.elearning.course.model.ELevel;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.course.model.RequiredItems;
import com.backend.elearning.course.model.SectionVM;
import com.backend.elearning.course.model.StaffCourseVM;
import com.backend.elearning.course.service.ContentUseCheck;
import com.backend.elearning.course.service.CourseAccess;
import com.backend.elearning.course.service.CoursePromotions;
import com.backend.elearning.course.service.CourseService;
import com.backend.elearning.course.service.SectionService;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.User;
import com.backend.elearning.identity.model.UserProfileVM;
import com.backend.elearning.identity.service.UserService;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.ApplicationEventPublisher;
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
    private final CoursePromotions coursePromotions;
    private final ApplicationEventPublisher eventPublisher;
    private static final String LECTURE_TYPE = "lecture";
    private static final String QUIZ_TYPE = "quiz";
    private static final String sortBy = "updatedAt";
    /** Students and visitors never see why an admin refused the course. */
    private static final String NO_REASON = "";
    /** For a title without any letter or digit that a slug can contain. */
    private static final String DEFAULT_SLUG = "course";

    public CourseServiceImpl(
            CourseRepository courseRepository,
            CategoryRepository categoryRepository,
            SectionService sectionService,
            QuizRepository quizRepository,
            LectureRepository lectureRepository,
            UserService userService,
            CourseEdits courseEdits,
            List<ContentUseCheck> contentUseChecks,
            CoursePromotions coursePromotions,
            ApplicationEventPublisher eventPublisher) {
        this.courseRepository = courseRepository;
        this.categoryRepository = categoryRepository;
        this.sectionService = sectionService;
        this.quizRepository = quizRepository;
        this.lectureRepository = lectureRepository;
        this.userService = userService;
        this.courseEdits = courseEdits;
        this.contentUseChecks = contentUseChecks;
        this.coursePromotions = coursePromotions;
        this.eventPublisher = eventPublisher;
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
        Sort sort = Sort.by(Sort.Direction.DESC, sortBy, "id");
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
    @Transactional
    public StaffCourseVM create(CoursePostVM coursePostVM) {
        log.info("received coursePostVM: {}", coursePostVM);
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        requireFreeTitle(coursePostVM.title(), null);
        Category category = categoryRepository
                .findById(coursePostVM.categoryId())
                .orElseThrow(() -> new ApplicationException(ErrorCode.CATEGORY_NOT_FOUND, coursePostVM.categoryId()));
        User user = userService.getByEmail(email);
        Course course = Course.builder()
                .title(coursePostVM.title())
                .headline(coursePostVM.headline())
                .description(coursePostVM.description())
                .objectives(coursePostVM.objectives())
                .requirements(coursePostVM.requirements())
                .targetAudiences(coursePostVM.targetAudiences())
                .imageId(Objects.equals(coursePostVM.image(), "") ? null : coursePostVM.image())
                .level(coursePostVM.level())
                .category(category)
                .user(user)
                .free(coursePostVM.free())
                .price(coursePostVM.free() ? null : coursePostVM.price())
                .status(CourseStatus.UNPUBLISHED)
                .slug(freeSlug(coursePostVM.title()))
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

        requireFreeTitle(coursePutVM.title(), courseId);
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

    /** Also locks the titles and slugs, so call it before {@link #freeSlug}. */
    private void requireFreeTitle(String title, Long courseId) {
        courseRepository.lockTitlesAndSlugs();
        if (courseRepository.countExistByTitle(title, courseId) > 0) {
            throw new ApplicationException(ErrorCode.COURSE_TITLE_DUPLICATED);
        }
    }

    private String freeSlug(String title) {
        String converted = ConvertTitleToSlug.convertTitleToSlug(title);
        String base = converted.isEmpty() ? DEFAULT_SLUG : converted;
        Set<String> taken = courseRepository.findSlugsStartingWith(base);
        String slug = base;
        for (int number = 2; taken.contains(slug); number++) {
            slug = base + "-" + number;
        }
        return slug;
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
        CourseRating rating = courseRepository.findRatings(List.of(course.getId())).stream()
                .findFirst()
                .orElse(CourseRating.NONE);

        AtomicInteger totalCurriculumCourse = new AtomicInteger();
        AtomicInteger totalDurationCourse = new AtomicInteger();
        course.getVisibleSections().forEach(section -> {
            Long sectionId = section.getId();
            List<Lecture> lectures = lectureRepository.findBySectionId(sectionId);
            int totalSeconds =
                    lectures.stream().mapToInt(lecture -> lecture.getDuration()).sum();
            totalDurationCourse.addAndGet(totalSeconds);
        });
        String formattedHours = convertSeconds(totalDurationCourse.get());

        List<SectionVM> sections = new ArrayList<>(course.getVisibleSections().stream()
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

        long discountedPrice = discountedPrice(course, coursePromotions.findRunningDiscounts(List.of(course.getId())));

        return CourseVM.fromModel(
                course,
                sections,
                (int) rating.count(),
                rating.average(),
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
        List<SectionVM> sections = new ArrayList<>(course.getVisibleSections().stream()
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
    @Transactional(readOnly = true)
    public RequiredItems getRequiredItems(Long courseId) {
        return new RequiredItems(
                lectureRepository.findIdsByCourseId(courseId), quizRepository.findGradableIdsByCourseId(courseId));
    }

    @Override
    public List<CourseListGetVM> getByUserId(Long userId) {
        log.info("received userId: {}", userId);
        return toListVMs(courseRepository.findByUserIdReturnSections(userId));
    }

    @Override
    @Cacheable(cacheNames = CourseCacheConfig.COURSE_SEARCH, condition = "#title == null || #title.isBlank()")
    public PageResponse<CourseListGetVM> getCoursesByMultiQuery(
            int pageNum,
            int pageSize,
            String title,
            Double rating,
            List<ELevel> level,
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
        Page<Course> coursePage = courseRepository.findByMultiQueryWithKeyword(
                pageable, title, rating, noFilterIfEmpty(level), noFilterIfEmpty(free), categoryName);
        return new PageResponse<>(
                pageNum,
                pageSize,
                coursePage.getTotalPages(),
                coursePage.getTotalElements(),
                toListVMs(coursePage.getContent()));
    }

    /** A parameter sent without a value, as in "level=", arrives as an empty list or as nulls. */
    private static <T> List<T> noFilterIfEmpty(List<T> values) {
        if (values == null) {
            return null;
        }
        List<T> sent = values.stream().filter(Objects::nonNull).toList();
        return sent.isEmpty() ? null : sent;
    }

    @Override
    @CacheEvict(
            cacheNames = {CourseCacheConfig.COURSE_SEARCH, CourseCacheConfig.COURSES_BY_CATEGORY},
            allEntries = true)
    @Transactional
    public void delete(Long id) {
        log.info("received courseId: {}", id);
        Course course = courseEdits.startCourseEdit(id);
        if (!course.getVisibleSections().isEmpty()) {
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
        CourseStatus oldStatus = course.getStatus();
        course.setStatus(newStatus);
        if (newStatus != oldStatus) {
            publishReview(courseId, oldStatus, newStatus);
        }
    }

    private void publishReview(Long courseId, CourseStatus oldStatus, CourseStatus newStatus) {
        CourseReviewResult result;
        if (newStatus == CourseStatus.PUBLISHED) {
            result = CourseReviewResult.APPROVED;
        } else {
            result = oldStatus == CourseStatus.PUBLISHED ? CourseReviewResult.TAKEN_DOWN : CourseReviewResult.REFUSED;
        }
        Long reviewerId =
                userService.getByEmail(SecurityUtils.currentUserEmail()).getId();
        eventPublisher.publishEvent(new CourseReviewedEvent(UUID.randomUUID(), courseId, result, reviewerId));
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
            missing.add(LectureServiceImpl.LECTURE_VIDEO);
        }
        if (!missing.isEmpty()) {
            throw new ApplicationException(ErrorCode.COURSE_NOT_READY, course.getId(), String.join(", ", missing));
        }
    }

    @Override
    @CacheEvict(
            cacheNames = {CourseCacheConfig.COURSE_SEARCH, CourseCacheConfig.COURSES_BY_CATEGORY},
            allEntries = true)
    public void clearCachedLists() {
        log.info("clearing the cached course lists");
    }

    @Override
    @Cacheable(CourseCacheConfig.COURSES_BY_CATEGORY)
    public List<CourseListGetVM> getCoursesByCategory(String categoryName, int pageNum, int pageSize) {
        Pageable pageable = PageRequest.of(pageNum, pageSize);
        Page<Course> coursePage =
                courseRepository.findByMultiQueryWithKeyword(pageable, null, null, null, null, categoryName);
        return toListVMs(coursePage.getContent());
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
        return Optional.ofNullable(getCourseListGetVMsByIds(List.of(id)).get(id))
                .orElseThrow(() -> new ApplicationException(ErrorCode.COURSE_NOT_FOUND, id));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, CourseListGetVM> getCourseListGetVMsByIds(Collection<Long> ids) {
        return toListVMs(courseRepository.findAllWithUserAndCategory(ids)).stream()
                .collect(Collectors.toMap(CourseListGetVM::id, Function.identity()));
    }

    /** Uses the same number of queries for any number of courses. */
    private List<CourseListGetVM> toListVMs(List<Course> courses) {
        List<Long> ids = courses.stream().map(Course::getId).toList();
        Map<Long, CourseRating> ratings = byCourse(courseRepository.findRatings(ids), CourseRating::courseId);
        Map<Long, LectureTotals> lectures = byCourse(lectureRepository.findTotals(ids), LectureTotals::courseId);
        Map<Long, QuizTotals> quizzes = byCourse(quizRepository.findTotals(ids), QuizTotals::courseId);
        Map<Long, Integer> discounts = coursePromotions.findRunningDiscounts(ids);
        return courses.stream()
                .map(course -> {
                    Long id = course.getId();
                    CourseRating rating = ratings.getOrDefault(id, CourseRating.NONE);
                    LectureTotals lectureTotals = lectures.getOrDefault(id, LectureTotals.NONE);
                    long items = lectureTotals.count()
                            + quizzes.getOrDefault(id, QuizTotals.NONE).count();
                    return CourseListGetVM.fromModel(
                            course,
                            convertSeconds(lectureTotals.seconds()),
                            (int) items,
                            rating.average(),
                            (int) rating.count(),
                            discountedPrice(course, discounts));
                })
                .toList();
    }

    private static long discountedPrice(Course course, Map<Long, Integer> discounts) {
        // A draft from before prices were required can have none.
        return course.isFree() || course.getPrice() == null
                ? 0
                : Discounts.apply(course.getPrice(), discounts.getOrDefault(course.getId(), 0));
    }

    private static <T> Map<Long, T> byCourse(List<T> rows, Function<T, Long> courseId) {
        return rows.stream().collect(Collectors.toMap(courseId, Function.identity()));
    }

    private String convertSeconds(long seconds) {
        if (seconds < 3600) {
            long minutes = seconds / 60;
            long remainingSeconds = seconds % 60;
            return minutes + " phút " + remainingSeconds + " giây";
        } else {
            long hours = seconds / 3600;
            long minutes = (seconds % 3600) / 60;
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
    public Set<Long> findCourseIdsOnSale(Collection<Long> ids) {
        return courseRepository.findIdsOnSale(ids);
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
