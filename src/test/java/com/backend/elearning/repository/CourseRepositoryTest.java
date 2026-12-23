package com.backend.elearning.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.backend.elearning.TestConfig;
import com.backend.elearning.course.internal.CourseRepository;
import com.backend.elearning.course.model.Category;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.CourseStatus;
import com.backend.elearning.course.model.Topic;
import com.backend.elearning.identity.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

@DataJpaTest
@Import({TestConfig.class})
public class CourseRepositoryTest {

    @Autowired
    private CourseRepository underTest;

    @Autowired
    private TestEntityManager entityManager;

    private Course course;

    @BeforeEach
    void setUp() {
        course = underTest.saveAndFlush(Course.builder().title("Course title").build());
    }

    @Test
    void countExistByTitle_countsCourse_whenTitleIsTakenByAnotherCourse() {
        assertThat(underTest.countExistByTitle("Course title", null)).isEqualTo(1);
        assertThat(underTest.countExistByTitle("Course title", course.getId() + 1))
                .isEqualTo(1);
    }

    @Test
    void countExistByTitle_ignoresCourse_whenItIsTheOneBeingUpdated() {
        assertThat(underTest.countExistByTitle("Course title", course.getId())).isZero();
    }

    @Nested
    class SearchByTeacher {

        private static final String TEACHER = "teacher@example.com";
        private static final Pageable FIRST_PAGE = PageRequest.of(0, 10);

        @BeforeEach
        void setUp() {
            Category category = entityManager.persist(new Category("Programming"));
            Topic topic = entityManager.persist(new Topic("Backend"));
            User teacher = entityManager.persist(User.builder().email(TEACHER).build());
            User otherTeacher = entityManager.persist(
                    User.builder().email("other@example.com").build());
            saveCourse("Java basics", CourseStatus.PUBLISHED, teacher, category, topic);
            saveCourse("Java advanced", CourseStatus.UNPUBLISHED, teacher, category, topic);
            saveCourse("Python basics", CourseStatus.PUBLISHED, teacher, category, topic);
            saveCourse("Java for others", CourseStatus.PUBLISHED, otherTeacher, category, topic);
            entityManager.flush();
        }

        @Test
        void findAllCustomByRole_returnsOnlyOwnCourses_whenKeywordMatchesOtherTeachersCourse() {
            assertThat(underTest.findAllCustomByRole(FIRST_PAGE, TEACHER, "java"))
                    .extracting(Course::getTitle)
                    .containsExactlyInAnyOrder("Java basics", "Java advanced");
        }

        @Test
        void findAllCustomByRole_returnsAllOwnCourses_whenKeywordIsMissing() {
            assertThat(underTest.findAllCustomByRole(FIRST_PAGE, TEACHER, null))
                    .extracting(Course::getTitle)
                    .containsExactlyInAnyOrder("Java basics", "Java advanced", "Python basics");
        }

        @Test
        void findAllCustomByRole_returnsEveryTeachersCourses_whenEmailIsMissing() {
            assertThat(underTest.findAllCustomByRole(FIRST_PAGE, null, "java"))
                    .extracting(Course::getTitle)
                    .containsExactlyInAnyOrder("Java basics", "Java advanced", "Java for others");
        }

        @Test
        void findAllCustomByRoleAndStatus_keepsTeacherAndStatusFilters_whenKeywordIsGiven() {
            assertThat(underTest.findAllCustomByRoleAndStatus(FIRST_PAGE, TEACHER, "java", CourseStatus.PUBLISHED))
                    .extracting(Course::getTitle)
                    .containsExactly("Java basics");
        }

        @Test
        void findAllCustomByRoleAndStatus_keepsStatusFilter_whenEmailIsMissing() {
            assertThat(underTest.findAllCustomByRoleAndStatus(FIRST_PAGE, null, "java", CourseStatus.PUBLISHED))
                    .extracting(Course::getTitle)
                    .containsExactlyInAnyOrder("Java basics", "Java for others");
        }

        private void saveCourse(String title, CourseStatus status, User teacher, Category category, Topic topic) {
            entityManager.persist(Course.builder()
                    .title(title)
                    .status(status)
                    .user(teacher)
                    .category(category)
                    .topic(topic)
                    .build());
        }
    }
}
