package com.backend.elearning.repository;

import com.backend.elearning.TestConfig;
import com.backend.elearning.order.model.Cart;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.internal.CourseRepository;
import com.backend.elearning.identity.model.Student;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@Import({TestConfig.class})
public class CourseRepositoryTest {

    @Autowired
    private CourseRepository underTest ;

    @Autowired
    private TestEntityManager entityManager;
//    @Test
//    @Transactional
//    @DirtiesContext
//        // Reload context to ensure a clean state
//    void canUpdateStatusCourseById() {
//        // given
//        Long courseId = 1L;
//        boolean expected = true;
//
//        Course course = Course.builder().id(courseId).title("Course title").publish(false).build();
//
//        underTest.saveAndFlush(course);
//
//        // when
//        underTest.updateStatusCourse(expected, course.getId());
//        underTest.flush();
//
//        // then
//        Optional<Course> courseOptional = underTest.findById(course.getId());
//        assertThat(courseOptional)
//                .isPresent()
//                .hasValueSatisfying(c -> {
//                    entityManager.refresh(c);
//                    assertThat(c.isPublish()).isEqualTo(expected);
//                });
//    }
}
