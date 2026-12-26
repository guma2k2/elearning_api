package com.backend.elearning.review.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.backend.elearning.TestConfig;
import com.backend.elearning.course.internal.CourseRepository;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.identity.internal.StudentRepository;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.review.model.Review;
import com.backend.elearning.review.model.ReviewStatus;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

@DataJpaTest
@Import({TestConfig.class})
public class ReviewRepositoryTest {

    @Autowired
    private ReviewRepository reviewRepository;

    @Autowired
    private CourseRepository courseRepository;

    @Autowired
    private StudentRepository studentRepository;

    @BeforeEach
    void setUp() {
        // Clearing the repositories before each test
        reviewRepository.deleteAll();
        courseRepository.deleteAll();
        studentRepository.deleteAll();

        // Setting up test data
        Student student1 = Student.builder()
                .email("student1@example.com")
                .firstName("firstName")
                .lastName("lastName")
                .password("1234567")
                .build();

        Student student2 = Student.builder()
                .email("student2@example.com")
                .firstName("firstName")
                .lastName("lastName")
                .password("1234567")
                .build();

        Course course1 = Course.builder().title("Course One").build();

        Course course2 = Course.builder().title("Course Two").build();

        studentRepository.saveAll(List.of(student1, student2));
        courseRepository.saveAll(List.of(course1, course2));

        Review review1 = Review.builder()
                .content("Great course!")
                .ratingStar(5)
                .status(ReviewStatus.PUBLISHED)
                .course(course1)
                .student(student1)
                .build();

        Review review2 = Review.builder()
                .content("Good course, but could be better.")
                .ratingStar(4)
                .status(ReviewStatus.PUBLISHED)
                .course(course1)
                .student(student2)
                .build();

        Review review3 = Review.builder()
                .content("Not worth the money.")
                .ratingStar(2)
                .status(ReviewStatus.PUBLISHED)
                .course(course2)
                .student(student1)
                .build();

        reviewRepository.saveAll(List.of(review1, review2, review3));
    }

    @Test
    void testCountByRatingAndCourse_WithExistingRating() {
        // Given
        Long courseId = courseRepository.findAll().get(0).getId();
        int ratingStar = 5;

        // When
        Long count = reviewRepository.countByRatingAndCourse(ratingStar, courseId);

        // Then
        assertEquals(1, count, "There should be 1 review with the given rating for the specified course");
    }

    @Test
    void testCountByRatingAndCourse_WithNonExistingRating() {
        // Given
        Long courseId = courseRepository.findAll().get(1).getId(); // Assuming course 2
        int ratingStar = 5;

        // When
        Long count = reviewRepository.countByRatingAndCourse(ratingStar, courseId);

        // Then
        assertEquals(0, count, "There should be 0 reviews with the given rating for the specified course");
    }
}
