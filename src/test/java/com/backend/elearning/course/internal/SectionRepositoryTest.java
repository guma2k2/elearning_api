package com.backend.elearning.course.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.backend.elearning.TestConfig;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.Section;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

@DataJpaTest
@Import({TestConfig.class})
public class SectionRepositoryTest {

    @Autowired
    private SectionRepository sectionRepository;

    @Autowired
    private CourseRepository courseRepository;

    private Section section;

    @BeforeEach
    void setUp() {
        Course course =
                courseRepository.save(Course.builder().title("Course title").build());
        section = sectionRepository.saveAndFlush(
                Section.builder().title("Section").course(course).build());
    }

    @Test
    void visibleSectionIsFound() {
        assertThat(sectionRepository.findCourseId(section.getId()))
                .contains(section.getCourse().getId());
        assertThat(sectionRepository.findByIdAndDeletedAtIsNull(section.getId()))
                .contains(section);
        assertThat(sectionRepository.findByIdReturnCourse(section.getId())).contains(section);
    }

    @Test
    void hiddenSectionIsNotFound() {
        section.setDeletedAt(LocalDateTime.now());
        sectionRepository.saveAndFlush(section);

        assertThat(sectionRepository.findCourseId(section.getId())).isEmpty();
        assertThat(sectionRepository.findByIdAndDeletedAtIsNull(section.getId()))
                .isEmpty();
        assertThat(sectionRepository.findByIdReturnCourse(section.getId())).isEmpty();
    }
}
