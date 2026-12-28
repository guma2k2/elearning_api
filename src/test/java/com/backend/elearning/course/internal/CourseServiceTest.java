package com.backend.elearning.course.internal;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.course.model.Category;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.CoursePostVM;
import com.backend.elearning.course.model.CourseStatus;
import com.backend.elearning.course.model.CourseVM;
import com.backend.elearning.course.model.ELevel;
import com.backend.elearning.course.model.Section;
import com.backend.elearning.course.service.ContentUseCheck;
import com.backend.elearning.course.service.CoursePromotions;
import com.backend.elearning.course.service.CourseService;
import com.backend.elearning.course.service.SectionService;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.User;
import com.backend.elearning.identity.service.UserService;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextImpl;

@ExtendWith(MockitoExtension.class)
public class CourseServiceTest {

    @Mock
    private CourseRepository courseRepository;

    @Mock
    private CategoryRepository categoryRepository;

    @Mock
    private SectionService sectionService;

    @Mock
    private QuizRepository quizRepository;

    @Mock
    private LectureRepository lectureRepository;

    @Mock
    private UserService userService;

    private CourseService courseService;

    @Mock
    private SecurityContext securityContext;

    @Mock
    private CourseEdits courseEdits;

    @Mock
    private ContentUseCheck contentUseCheck;

    @Mock
    private CoursePromotions coursePromotions;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private Authentication authentication;

    @BeforeEach
    void beforeEach() {
        courseService = new CourseServiceImpl(
                courseRepository,
                categoryRepository,
                sectionService,
                quizRepository,
                lectureRepository,
                userService,
                courseEdits,
                List.of(contentUseCheck),
                coursePromotions,
                eventPublisher);
        SecurityContextHolder.setContext(securityContext);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void givenValidCoursePostVM_whenCreateCourse_thenCourseShouldBeCreated() {
        // Given
        CoursePostVM coursePostVM = new CoursePostVM(
                null,
                "Test Course",
                "Course Headline",
                new String[] {"Objective 1", "Objective 2"},
                new String[] {"Requirement 1"},
                new String[] {"Target Audience 1"},
                "Course Description",
                ELevel.AllLevel,
                100000L,
                "image.png",
                false,
                1);
        String email = "test@example.com";
        User user = User.builder()
                .firstName("first name")
                .lastName("last name")
                .email(email)
                .build();
        Category category = Category.builder()
                .id(1)
                .name("cat name")
                .publish(true)
                .parent(null)
                .build();

        Course course = Course.builder()
                .id(1L)
                .title("Test Course")
                .slug("java-programming-basics")
                .headline("Course Headline")
                .objectives(new String[] {"Objective 1", "Objective 2"})
                .requirements(new String[] {"Requirement 1"})
                .targetAudiences(new String[] {"Target Audience 1"})
                .description(coursePostVM.description())
                .imageId(coursePostVM.image())
                .level(ELevel.Beginner)
                .free(true)
                .status(CourseStatus.PUBLISHED)
                .price(100000L)
                .user(user) // Assuming `user` is a pre-existing User object
                .category(category) // Assuming `category` is a pre-existing Category object
                .build();

        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.getName()).thenReturn(email);
        given(courseRepository.countExistByTitle(coursePostVM.title(), null)).willReturn(0L);
        given(categoryRepository.findByIdForShare(coursePostVM.categoryId())).willReturn(Optional.of(category));
        given(userService.getByEmailForShare(anyString())).willReturn(user);
        given(courseRepository.save(Mockito.any(Course.class))).willReturn(course);

        // When
        CourseVM courseVM = courseService.create(coursePostVM).course();

        // Then
        assertNotNull(courseVM);
        assertEquals("Test Course", courseVM.title());
    }

    @Test
    void givenCoursePostVMWithExistingTitle_whenCreateCourse_thenThrowDuplicateException() {
        // Given
        CoursePostVM coursePostVM = new CoursePostVM(
                null,
                "Existing Course",
                "Course Headline",
                new String[] {"Objective 1", "Objective 2"},
                new String[] {"Requirement 1"},
                new String[] {"Target Audience 1"},
                "Course Description",
                ELevel.Beginner,
                100L,
                "image.png",
                false,
                1);
        String email = "test@example.com";
        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.getName()).thenReturn(email);
        given(courseRepository.countExistByTitle(coursePostVM.title(), null)).willReturn(1L);

        // When/Then
        assertThrows(ApplicationException.class, () -> courseService.create(coursePostVM));
    }

    @Test
    void testUpdateCourse_Success() {
        SecurityContextHolder.setContext(
                new SecurityContextImpl(new TestingAuthenticationToken("admin", null, ERole.ROLE_ADMIN.name())));
        // Given

        Long userId = 1L;
        String email = "test@example.com";
        User user = User.builder()
                .id(userId)
                .firstName("first name")
                .lastName("last name")
                .email(email)
                .build();
        Long courseId = 1L;

        Category category = new Category();
        category.setId(2);
        category.setName("cat name");
        category.setPublish(true);
        category.setParent(null);

        Course oldCourse = new Course();
        oldCourse.setId(courseId);
        oldCourse.setTitle("Old Title");
        oldCourse.setCategory(new Category());
        oldCourse.getCategory().setId(1);
        oldCourse.setFree(false);
        oldCourse.setPrice(200L);
        oldCourse.setUser(user);
        oldCourse.setStatus(CourseStatus.PUBLISHED);

        CoursePostVM coursePutVM = new CoursePostVM(
                courseId,
                "New Title",
                "New Headline",
                new String[] {"Objective 1", "Objective 2"},
                new String[] {"Requirement 1"},
                new String[] {"Target Audience 1"},
                "New Description",
                ELevel.AllLevel,
                300L,
                "new-image.png",
                false,
                2);

        when(courseEdits.startCourseEdit(courseId)).thenReturn(oldCourse);
        when(courseRepository.countExistByTitle(coursePutVM.title(), courseId)).thenReturn(0L);
        when(categoryRepository.findByIdForShare(coursePutVM.categoryId())).thenReturn(Optional.of(category));
        when(courseRepository.save(oldCourse)).thenReturn(oldCourse);

        CourseVM result = courseService.update(coursePutVM, courseId).course();

        // Then
        assertNotNull(result);
        assertEquals(coursePutVM.title(), result.title());
        assertEquals(coursePutVM.headline(), result.headline());
        assertArrayEquals(coursePutVM.objectives(), result.objectives());
        assertArrayEquals(coursePutVM.requirements(), result.requirements());
        assertArrayEquals(coursePutVM.targetAudiences(), result.targetAudiences());
        assertEquals(coursePutVM.description(), result.description());
        assertEquals(coursePutVM.price(), result.price());
        assertEquals(coursePutVM.image(), result.image());

        verify(courseRepository).countExistByTitle(coursePutVM.title(), courseId);
        verify(categoryRepository).findByIdForShare(coursePutVM.categoryId());
        verify(courseRepository).save(oldCourse);
    }

    @Test
    void delete_shouldThrowBadRequestException_whenCourseHasSections() {
        SecurityContextHolder.setContext(
                new SecurityContextImpl(new TestingAuthenticationToken("admin", null, ERole.ROLE_ADMIN.name())));
        // Given
        Course course = new Course();
        course.setId(1L);
        course.setSections(Collections.singletonList(new Section())); // Course has a section
        when(courseEdits.startCourseEdit(1L)).thenReturn(course);

        // When & Then
        assertThrows(ApplicationException.class, () -> courseService.delete(1L));
    }

    @Test
    void delete_shouldDeleteCourse_whenAllConditionsAreMet() {
        SecurityContextHolder.setContext(
                new SecurityContextImpl(new TestingAuthenticationToken("admin", null, ERole.ROLE_ADMIN.name())));
        // Given
        Course course = new Course();
        course.setId(1L);
        course.setSections(Collections.emptyList()); // No sections
        when(courseEdits.startCourseEdit(1L)).thenReturn(course);

        // When
        courseService.delete(1L);

        // Then
        verify(courseRepository).delete(course);
    }
}
