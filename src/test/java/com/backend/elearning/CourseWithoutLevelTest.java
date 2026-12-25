package com.backend.elearning;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.course.model.Course;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** A new course has no level until it is edited. It must not break the pages that show it. */
class CourseWithoutLevelTest extends CourseApiTest {

    @BeforeEach
    void removeLevel() {
        updateCourse(course -> course.setLevel(null));
    }

    @Test
    void cartShowsTheCourse() throws Exception {
        RequestPostProcessor student = as(otherStudent, "STUDENT");

        expectEmptyLevel(post("/api/v1/carts/add-to-cart/course/{id}", courseId), student);
        expectEmptyLevel(get("/api/v1/carts"), student);
    }

    @Test
    void ordersShowTheCourse() throws Exception {
        RequestPostProcessor student = as(otherStudent, "STUDENT");
        mockMvc.perform(post("/api/v1/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"order_details": [{"course_id": %d}]}""".formatted(courseId))
                        .with(student))
                .andExpect(jsonPath("$.status").value("200"));

        expectEmptyLevel(get("/api/v1/orders/user"), student);
    }

    @Test
    void courseListsShowTheCourse() throws Exception {
        RequestPostProcessor student = as(enrolledStudent, "STUDENT");
        String title = entityManager.find(Course.class, courseId).getTitle();

        expectEmptyLevel(get("/api/v1/learning-course/student"), student);
        expectEmptyLevel(get("/api/v1/courses/search").param("keyword", title), student);
    }

    private void expectEmptyLevel(MockHttpServletRequestBuilder request, RequestPostProcessor caller) throws Exception {
        mockMvc.perform(request.with(caller))
                .andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath("$.data..level").value(contains("")));
    }
}
