package com.backend.elearning.course.controller;

import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.backend.elearning.common.security.JWTUtil;
import com.backend.elearning.common.security.TokenSessions;
import com.backend.elearning.course.model.CourseListGetVM;
import com.backend.elearning.course.service.CourseService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.ObjectMapper;

@AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(
        controllers = CourseController.class,
        excludeAutoConfiguration = {UserDetailsServiceAutoConfiguration.class, SecurityAutoConfiguration.class})
public class CourseControllerTest {

    @MockitoBean
    private JWTUtil jwtUtil;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @MockitoBean
    private TokenSessions tokenSessions;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private CourseService courseService;

    @Test
    void testDeleteCourseById() throws Exception {
        // Given
        Long courseId = 1L;

        // Mock the behavior of courseService to do nothing when deleting the course
        doNothing().when(courseService).delete(courseId);

        // When
        ResultActions resultActions =
                mockMvc.perform(delete("/api/v1/admin/courses/{id}", courseId).contentType(MediaType.APPLICATION_JSON));

        // Then
        resultActions.andExpect(status().isOk());

        // Verify that the delete method in courseService was called with the correct courseId
        verify(courseService).delete(courseId);
    }

    @Test
    void getCoursesByCategory_ShouldReturnCourses_WhenCategoryNameIsGiven() throws Exception {
        CourseListGetVM course = new CourseListGetVM(
                1L,
                "Course 1",
                "Headline 1",
                "Beginner",
                "course-1",
                "10 hours",
                12,
                4.5,
                100,
                "image1.jpg",
                1999L,
                1000L,
                false,
                "John Doe");
        when(courseService.getCoursesByCategory("java", 0, 10)).thenReturn(List.of(course));

        mockMvc.perform(get("/api/v1/courses/category/{categoryName}", "java")
                        .param("pageNum", "0")
                        .param("pageSize", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath("$.data[0].id").value(1))
                .andExpect(jsonPath("$.data[0].title").value("Course 1"))
                .andExpect(jsonPath("$.data[0].average_rating").value(4.5))
                .andExpect(jsonPath("$.data[0].price").value(1999))
                .andExpect(jsonPath("$.data[0].discounted_price").value(1000))
                .andExpect(jsonPath("$.data[0].created_by").value("John Doe"));
    }
}
