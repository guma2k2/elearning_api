package com.backend.elearning.course.internal;

import static com.backend.elearning.common.constant.Constants.Search.SEARCH_SPEC_OPERATOR;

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
import com.backend.elearning.course.model.CourseSpecificationBuilder;
import com.backend.elearning.course.model.CourseStatus;
import com.backend.elearning.course.model.CourseStatusPostVM;
import com.backend.elearning.course.model.CourseVM;
import com.backend.elearning.course.model.Curriculum;
import com.backend.elearning.course.model.ECurriculumType;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.course.model.Quiz;
import com.backend.elearning.course.model.SectionVM;
import com.backend.elearning.course.model.SpecSearchCriteria;
import com.backend.elearning.course.model.Topic;
import com.backend.elearning.course.service.CourseAccess;
import com.backend.elearning.course.service.CourseService;
import com.backend.elearning.course.service.SectionService;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.User;
import com.backend.elearning.identity.model.UserProfileVM;
import com.backend.elearning.identity.service.UserService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class CourseServiceImpl implements CourseService {

    private final EntityManager entityManager;

    private final CourseRepository courseRepository;
    private final CategoryRepository categoryRepository;
    private final TopicRepository topicRepository;
    private final SectionService sectionService;
    private final QuizRepository quizRepository;
    private final LectureRepository lectureRepository;
    private final UserService userService;
    private static final String LECTURE_TYPE = "lecture";
    private static final String QUIZ_TYPE = "quiz";
    private static final String sortBy = "updatedAt";

    public CourseServiceImpl(
            EntityManager entityManager,
            CourseRepository courseRepository,
            CategoryRepository categoryRepository,
            TopicRepository topicRepository,
            SectionService sectionService,
            QuizRepository quizRepository,
            LectureRepository lectureRepository,
            UserService userService) {
        this.entityManager = entityManager;
        this.courseRepository = courseRepository;
        this.categoryRepository = categoryRepository;
        this.topicRepository = topicRepository;
        this.sectionService = sectionService;
        this.quizRepository = quizRepository;
        this.lectureRepository = lectureRepository;
        this.userService = userService;
    }

    @Override
    public PageResponse<CourseVM> getPageableCourses(int pageNum, int pageSize, String keyword, CourseStatus status) {
        log.info("received pageNum: {}, pageSize: {}, keyword: {}, status: {}", pageNum, pageSize, keyword, status);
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
        List<CourseVM> courseVMS = new ArrayList<>();
        Pageable pageable = PageRequest.of(pageNum, pageSize, sort);
        Page<Course> coursePage = null;
        if (status != null) {
            coursePage = courseRepository.findAllCustomByRoleAndStatus(pageable, email, keyword, status);
        } else {
            coursePage = courseRepository.findAllCustomByRole(pageable, email, keyword);
        }
        List<Course> courses = coursePage.getContent();
        for (Course course : courses) {
            courseVMS.add(CourseVM.fromModel(course, new ArrayList<>(), 0, 0.0, 0, "", null, false, 0L));
        }
        return new PageResponse<>(
                pageNum, pageSize, coursePage.getTotalPages(), coursePage.getTotalElements(), courseVMS);
    }

    @Override
    @CacheEvict(
            cacheNames = {CourseCacheConfig.COURSE_SEARCH, CourseCacheConfig.COURSES_BY_CATEGORY},
            allEntries = true)
    public CourseVM create(CoursePostVM coursePostVM) {
        log.info("received coursePostVM: {}", coursePostVM);
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        if (courseRepository.countExistByTitle(coursePostVM.title(), null) > 0) {
            throw new ApplicationException(ErrorCode.COURSE_TITLE_DUPLICATED);
        }
        Category category = categoryRepository
                .findById(coursePostVM.categoryId())
                .orElseThrow(() -> new ApplicationException(ErrorCode.CATEGORY_NOT_FOUND));
        Topic topic = topicRepository
                .findById(coursePostVM.topicId())
                .orElseThrow(() -> new ApplicationException(ErrorCode.TOPIC_NOT_FOUND));
        User user = userService.getByEmail(email);
        String slug = ConvertTitleToSlug.convertTitleToSlug(coursePostVM.title());
        Course course = Course.builder()
                .title(coursePostVM.title())
                .category(category)
                .topic(topic)
                .user(user)
                .free(true)
                .status(CourseStatus.UNPUBLISHED)
                .slug(slug)
                .build();
        if (!course.isFree()) {
            course.setPrice(coursePostVM.price());
        }
        return CourseVM.fromModel(courseRepository.save(course), new ArrayList<>(), 0, 0.0, 0, "", null, false, 0L);
    }

    @Override
    @CacheEvict(
            cacheNames = {CourseCacheConfig.COURSE_SEARCH, CourseCacheConfig.COURSES_BY_CATEGORY},
            allEntries = true)
    public CourseVM update(CoursePostVM coursePutVM, Long userId, Long courseId) {
        log.info("received coursePutVM: {}", coursePutVM);
        Course oldCourse = courseRepository
                .findByIdReturnSections(courseId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.COURSE_NOT_FOUND, courseId));
        CourseAccess.requireOwnerOrAdmin(oldCourse);

        if (courseRepository.countExistByTitle(coursePutVM.title(), courseId) > 0) {
            throw new ApplicationException(ErrorCode.COURSE_TITLE_DUPLICATED);
        }
        if (!Objects.equals(oldCourse.getCategory().getId(), coursePutVM.categoryId())) {
            Category category =
                    categoryRepository.findById(coursePutVM.categoryId()).orElseThrow();
            oldCourse.setCategory(category);
        }

        if (!Objects.equals(oldCourse.getTopic().getId(), coursePutVM.topicId())) {
            Topic topic = topicRepository.findById(coursePutVM.topicId()).orElseThrow();
            oldCourse.setTopic(topic);
        }
        oldCourse.setTitle(coursePutVM.title());
        oldCourse.setHeadline(coursePutVM.headline());
        oldCourse.setObjectives(coursePutVM.objectives());
        oldCourse.setRequirements(coursePutVM.requirements());
        oldCourse.setDescription(coursePutVM.description());
        oldCourse.setTargetAudiences(coursePutVM.targetAudiences());
        oldCourse.setFree(coursePutVM.free());
        oldCourse.setStatus(CourseStatus.UNPUBLISHED);
        if (!coursePutVM.free()) {
            oldCourse.setPrice(coursePutVM.price());
        }
        if (!Objects.equals(coursePutVM.image(), "")) {
            oldCourse.setImageId(coursePutVM.image());
        }
        if (coursePutVM.level() != null) {
            oldCourse.setLevel(coursePutVM.level());
        }
        return CourseVM.fromModel(courseRepository.save(oldCourse), new ArrayList<>(), 0, 0.0, 0, "", null, false, 0L);
    }

    @Override
    public CourseVM getCourseById(Long id) {
        return toDetail(findCourse(id), sectionService::getOutlineById);
    }

    @Override
    public CourseVM getCourseByIdForStaff(Long id) {
        Course course = findCourse(id);
        CourseAccess.requireOwnerOrAdmin(course);
        return toDetail(course, sectionId -> sectionService.getById(sectionId, null));
    }

    private Course findCourse(Long id) {
        return courseRepository
                .findByIdReturnSections(id)
                .orElseThrow(() -> new ApplicationException(ErrorCode.COURSE_NOT_FOUND, id));
    }

    private CourseVM toDetail(Course course, Function<Long, SectionVM> loadSection) {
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
                discountedPrice);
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

        CourseVM courseVM =
                CourseVM.fromModel(course, sections, 0, 0.0, totalCurriculumCourse.get(), "", null, true, 0L);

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
            String categoryName,
            Integer topicId) {
        log.info(
                "received pageNum: {}, pageSize: {}, title: {}, rating: {}, level: {}, free: {}, categoryName: {}, "
                        + "topicId: {}",
                pageNum,
                pageSize,
                title,
                rating,
                level,
                free,
                categoryName,
                topicId);
        Pageable pageable = PageRequest.of(pageNum, pageSize);
        Page<Course> coursePage = courseRepository.findByMultiQueryWithKeyword(
                pageable, title, rating, level, free, categoryName, topicId);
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
    public void delete(Long id) {
        log.info("received courseId: {}", id);
        Course course = courseRepository
                .findByIdReturnSections(id)
                .orElseThrow(() -> new ApplicationException(ErrorCode.COURSE_NOT_FOUND, id));
        CourseAccess.requireOwnerOrAdmin(course);
        if (course.getSections().size() > 0) {
            throw new ApplicationException(ErrorCode.COURSE_HAS_SECTIONS, id);
        }
        courseRepository.delete(course);
    }

    @Override
    @CacheEvict(
            cacheNames = {CourseCacheConfig.COURSE_SEARCH, CourseCacheConfig.COURSES_BY_CATEGORY},
            allEntries = true)
    public void updateStatusCourse(CourseStatusPostVM courseStatusPostVM, Long courseId) {
        log.info("received status: {}, courseId: {}", courseStatusPostVM, courseId);
        Course course = courseRepository
                .findById(courseId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.COURSE_NOT_FOUND, courseId));
        if (courseStatusPostVM.status().equals(CourseStatus.UNPUBLISHED) && courseStatusPostVM.reason() != null) {
            course.setReasonRefused(courseStatusPostVM.reason());
        }
        course.setStatus(courseStatusPostVM.status());
        courseRepository.saveAndFlush(course);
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
                courseRepository.findByMultiQueryWithKeyword(pageable, null, null, null, null, categoryName, null);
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
    public PageResponse<CourseVM> advanceSearchWithSpecifications(
            Pageable pageable, String[] course, String[] category) {
        log.info(pageable.toString());
        if (course != null && category != null) {
            return searchByCourseWithJoin(pageable, course, category);
        } else if (course != null) {
            CourseSpecificationBuilder builder = new CourseSpecificationBuilder();

            Pattern pattern = Pattern.compile(SEARCH_SPEC_OPERATOR);
            for (String c : course) {
                Matcher matcher = pattern.matcher(c);
                if (matcher.find()) {
                    log.info(matcher.group(3));
                    builder.with(
                            matcher.group(1), matcher.group(2), matcher.group(3), matcher.group(4), matcher.group(5));
                }
            }

            Page<Course> coursePage = courseRepository.findAll(builder.build(), pageable);
            List<CourseVM> courseVMS = new ArrayList<>();
            List<Course> courses = coursePage.getContent();
            for (Course c : courses) {
                courseVMS.add(CourseVM.fromModel(c, new ArrayList<>(), 0, 0.0, 0, "", null, false, 0L));
            }
            return new PageResponse<>(
                    pageable.getPageNumber(),
                    pageable.getPageSize(),
                    coursePage.getTotalPages(),
                    coursePage.getTotalElements(),
                    courseVMS);
        }

        return null;
    }

    public PageResponse<CourseVM> searchByCourseWithJoin(Pageable pageable, String[] course, String[] category) {
        CriteriaBuilder builder = entityManager.getCriteriaBuilder();
        CriteriaQuery<Course> query = builder.createQuery(Course.class);
        Root<Course> courseRoot = query.from(Course.class);
        Join<Category, Course> categoryRoot = courseRoot.join("category");

        List<Predicate> coursePreList = new ArrayList<>();
        Pattern pattern = Pattern.compile(SEARCH_SPEC_OPERATOR);
        for (String c : course) {
            Matcher matcher = pattern.matcher(c);
            if (matcher.find()) {
                SpecSearchCriteria searchCriteria = new SpecSearchCriteria(
                        matcher.group(1), matcher.group(2), matcher.group(3), matcher.group(4), matcher.group(5));
                coursePreList.add(toCoursePredicate(courseRoot, builder, searchCriteria));
            }
        }

        List<Predicate> categoryPreList = new ArrayList<>();
        for (String c : category) {
            Matcher matcher = pattern.matcher(c);
            if (matcher.find()) {
                SpecSearchCriteria searchCriteria = new SpecSearchCriteria(
                        matcher.group(1), matcher.group(2), matcher.group(3), matcher.group(4), matcher.group(5));
                categoryPreList.add(toCategoryPredicate(categoryRoot, builder, searchCriteria));
            }
        }

        Predicate coursePre = builder.or(coursePreList.toArray(new Predicate[0]));
        Predicate categoryPre = builder.or(categoryPreList.toArray(new Predicate[0]));

        Predicate finalPre = builder.and(coursePre, categoryPre);

        query.where(finalPre);

        List<Course> courses = entityManager
                .createQuery(query)
                .setFirstResult(pageable.getPageNumber())
                .setMaxResults(pageable.getPageSize())
                .getResultList();
        List<CourseVM> courseVMS = new ArrayList<>();
        for (Course c : courses) {
            courseVMS.add(CourseVM.fromModel(c, new ArrayList<>(), 0, 0.0, 0, "", null, false, 0L));
        }
        long count = countCourseJoinCategory(course, category);
        int totalPages = 0;
        if (count % pageable.getPageSize() == 0) {
            totalPages = (int) (count / pageable.getPageSize());
        } else {
            totalPages = (int) (count / pageable.getPageSize()) + 1;
        }
        return new PageResponse<>(pageable.getPageNumber(), pageable.getPageSize(), totalPages, count, courseVMS);
    }

    private long countCourseJoinCategory(String[] course, String[] category) {
        CriteriaBuilder builder = entityManager.getCriteriaBuilder();
        CriteriaQuery<Long> query = builder.createQuery(Long.class);
        Root<Course> courseRoot = query.from(Course.class);
        Join<Category, Course> categoryRoot = courseRoot.join("category");
        List<Predicate> coursePreList = new ArrayList<>();
        Pattern pattern = Pattern.compile(SEARCH_SPEC_OPERATOR);
        for (String c : course) {
            Matcher matcher = pattern.matcher(c);
            if (matcher.find()) {
                SpecSearchCriteria searchCriteria = new SpecSearchCriteria(
                        matcher.group(1), matcher.group(2), matcher.group(3), matcher.group(4), matcher.group(5));
                coursePreList.add(toCoursePredicate(courseRoot, builder, searchCriteria));
            }
        }

        List<Predicate> categoryPreList = new ArrayList<>();
        for (String c : category) {
            Matcher matcher = pattern.matcher(c);
            if (matcher.find()) {
                SpecSearchCriteria searchCriteria = new SpecSearchCriteria(
                        matcher.group(1), matcher.group(2), matcher.group(3), matcher.group(4), matcher.group(5));
                categoryPreList.add(toCategoryPredicate(categoryRoot, builder, searchCriteria));
            }
        }

        Predicate coursePre = builder.or(coursePreList.toArray(new Predicate[0]));
        Predicate categoryPre = builder.or(categoryPreList.toArray(new Predicate[0]));
        Predicate finalPre = builder.and(coursePre, categoryPre);
        query.select(builder.count(courseRoot));
        query.where(finalPre);
        return entityManager.createQuery(query).getSingleResult();
    }

    private Predicate toCoursePredicate(Root<Course> root, CriteriaBuilder builder, SpecSearchCriteria criteria) {
        return switch (criteria.getOperation()) {
            case EQUALITY -> builder.equal(root.get(criteria.getKey()), criteria.getValue());
            case NEGATION -> builder.notEqual(root.get(criteria.getKey()), criteria.getValue());
            case GREATER_THAN ->
                builder.greaterThan(
                        root.get(criteria.getKey()), criteria.getValue().toString());
            case LESS_THAN ->
                builder.lessThan(
                        root.get(criteria.getKey()), criteria.getValue().toString());
            case LIKE ->
                builder.like(
                        root.get(criteria.getKey()), "%" + criteria.getValue().toString() + "%");
            case STARTS_WITH -> builder.like(root.get(criteria.getKey()), criteria.getValue() + "%");
            case ENDS_WITH -> builder.like(root.get(criteria.getKey()), "%" + criteria.getValue());
            case CONTAINS -> builder.like(root.get(criteria.getKey()), "%" + criteria.getValue() + "%");
        };
    }

    private Predicate toCategoryPredicate(
            Join<Category, Course> root, CriteriaBuilder builder, SpecSearchCriteria criteria) {
        return switch (criteria.getOperation()) {
            case EQUALITY -> builder.equal(root.get(criteria.getKey()), criteria.getValue());
            case NEGATION -> builder.notEqual(root.get(criteria.getKey()), criteria.getValue());
            case GREATER_THAN ->
                builder.greaterThan(
                        root.get(criteria.getKey()), criteria.getValue().toString());
            case LESS_THAN ->
                builder.lessThan(
                        root.get(criteria.getKey()), criteria.getValue().toString());
            case LIKE ->
                builder.like(
                        root.get(criteria.getKey()), "%" + criteria.getValue().toString() + "%");
            case STARTS_WITH -> builder.like(root.get(criteria.getKey()), criteria.getValue() + "%");
            case ENDS_WITH -> builder.like(root.get(criteria.getKey()), "%" + criteria.getValue());
            case CONTAINS -> builder.like(root.get(criteria.getKey()), "%" + criteria.getValue() + "%");
        };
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
