package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;

import com.backend.elearning.course.model.Course;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.review.model.Review;
import com.backend.elearning.review.model.ReviewStatus;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

/** The four numbers of the dashboard (spec 016, B4). Admins also see the rows of other tests. */
class DashboardTest extends StatisticApiTest {

    @Test
    void anOrderWithTwoCoursesCountsOnce() throws Exception {
        String instructor = owner;
        Long first = courseId;
        Long second = newCourseOf(instructor, 300_000);
        int before = number("total_orders");

        pay(placeOrder(null, first, second), "24");
        placeOrder(null, first, second);
        assertThat(dashboard(instructor(instructor))).containsEntry("total_orders", 0);
        assertThat(number("total_orders")).isEqualTo(before);

        pay(placeOrder(null, first, second), PAID);
        assertThat(dashboard(instructor(instructor))).containsEntry("total_orders", 1);
        assertThat(number("total_orders")).isEqualTo(before + 1);
    }

    @Test
    void aStudentOfThreeCoursesCountsOnce() throws Exception {
        String instructor = owner;
        String buyer = student;
        giveCourse(buyer, courseId);
        giveCourse(buyer, newCourseOf(instructor, 100_000));
        giveCourse(buyer, newCourseOf(instructor, 100_000));

        // Each of the three courses also has a student of its own.
        assertThat(dashboard(instructor(instructor)))
                .containsEntry("total_students", 4)
                .containsEntry("total_courses", 3);
    }

    @Test
    void unverifiedAccountsDoNotCount() throws Exception {
        int before = number("total_students");
        saveStudent("unverified-" + code, false);
        assertThat(number("total_students")).isEqualTo(before);

        saveStudent("verified-" + code, true);
        assertThat(number("total_students")).isEqualTo(before + 1);
    }

    @Test
    void onlyApprovedReviewsCount() throws Exception {
        int before = number("total_reviews");
        saveReview(ReviewStatus.UNDER_REVIEW);
        saveReview(ReviewStatus.UNPUBLISHED);
        assertThat(number("total_reviews")).isEqualTo(before);
        assertThat(dashboard(instructor(owner))).containsEntry("total_reviews", 0);

        saveReview(ReviewStatus.PUBLISHED);
        assertThat(number("total_reviews")).isEqualTo(before + 1);
        assertThat(dashboard(instructor(owner))).containsEntry("total_reviews", 1);
    }

    @Test
    void anInstructorWithoutDataSeesZeros() throws Exception {
        assertThat(dashboard(instructor(otherInstructor)))
                .isEqualTo(Map.of("total_orders", 0, "total_reviews", 0, "total_courses", 0, "total_students", 0));
    }

    @Test
    @Transactional
    void aSystemWithoutDataShowsZeros() throws Exception {
        // Rolled back after the test.
        jdbcTemplate.execute("truncate orders, review, course, student cascade");

        assertThat(dashboard(admin))
                .isEqualTo(Map.of("total_orders", 0, "total_reviews", 0, "total_courses", 0, "total_students", 0));
    }

    private int number(String field) throws Exception {
        return (int) dashboard(admin).get(field);
    }

    private void saveStudent(String email, boolean verified) {
        transaction.executeWithoutResult(_ -> entityManager.persist(Student.builder()
                .email(email)
                .password("")
                .active(verified)
                .emailVerified(verified)
                .build()));
    }

    private void saveReview(ReviewStatus status) {
        transaction.executeWithoutResult(_ -> entityManager.persist(Review.builder()
                .course(entityManager.getReference(Course.class, courseId))
                .student(findStudent(student))
                .content("Good")
                .ratingStar(5)
                .status(status)
                .build()));
    }
}
