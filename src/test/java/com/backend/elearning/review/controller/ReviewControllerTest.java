package com.backend.elearning.review.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.common.security.JWTUtil;
import com.backend.elearning.common.security.TokenSessions;
import com.backend.elearning.course.model.CourseGetVM;
import com.backend.elearning.identity.model.UserGetVM;
import com.backend.elearning.review.model.ReviewGetListVM;
import com.backend.elearning.review.model.ReviewPostVM;
import com.backend.elearning.review.model.ReviewPutVM;
import com.backend.elearning.review.model.ReviewStatus;
import com.backend.elearning.review.model.ReviewStatusPostVM;
import com.backend.elearning.review.model.ReviewVM;
import com.backend.elearning.review.service.ReviewService;
import java.time.Instant;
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
import tools.jackson.databind.ObjectMapper;

@AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(
        controllers = ReviewController.class,
        excludeAutoConfiguration = {UserDetailsServiceAutoConfiguration.class, SecurityAutoConfiguration.class})
public class ReviewControllerTest {

    @MockitoBean
    private JWTUtil jwtUtil;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @MockitoBean
    private TokenSessions tokenSessions;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    ReviewService reviewService;

    @Autowired
    private ObjectMapper objectMapper;

    private static final UserGetVM STUDENT =
            new UserGetVM(1L, "John", "Doe", "john.doe@example.com", "photoUrl", "ROLE_STUDENT");

    @Test
    void createReview_ShouldReturnReview_WhenReviewCreated() throws Exception {
        ReviewPostVM request = new ReviewPostVM(1L, "Great course!", 5);
        when(reviewService.createReviewForProduct(request)).thenReturn(review("Great course!", 5));

        mockMvc.perform(post("/api/v1/reviews")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath("$.data.content").value("Great course!"))
                .andExpect(jsonPath("$.data.rating_star").value(5))
                .andExpect(jsonPath("$.data.student.first_name").value("John"))
                .andExpect(jsonPath("$.data.created_at").value("2024-08-29T10:00:00Z"))
                .andExpect(jsonPath("$.data.status").value("PUBLISHED"));
    }

    @Test
    void createReview_ShouldNotCallService_WhenRatingStarIsMissing() throws Exception {
        ReviewPostVM request = new ReviewPostVM(1L, "Great course!", null);

        mockMvc.perform(post("/api/v1/reviews")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("400"));
        verifyNoInteractions(reviewService);
    }

    @Test
    void updateReview_ShouldReturnUpdatedReview_WhenReviewUpdated() throws Exception {
        ReviewPutVM request = new ReviewPutVM("Updated review content", 4);
        when(reviewService.updateReview(request, 1L)).thenReturn(review("Updated review content", 4));

        mockMvc.perform(put("/api/v1/reviews/{id}", 1L)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath("$.data.content").value("Updated review content"))
                .andExpect(jsonPath("$.data.rating_star").value(4));
    }

    @Test
    void getPageableReviews_ShouldReturnPagedReviews_WhenValidParams() throws Exception {
        CourseGetVM course =
                new CourseGetVM(1L, "Course Title", "Course Headline", "Course Description", "Beginner", "imageUrl");
        ReviewGetListVM review = new ReviewGetListVM(
                1L,
                "Great course!",
                5,
                STUDENT,
                course,
                Instant.parse("2024-08-29T10:00:00Z"),
                Instant.parse("2024-08-29T10:00:00Z"),
                "PUBLISHED",
                "Rude");
        when(reviewService.getPageableReviews(0, 10, "course", ReviewStatus.PUBLISHED))
                .thenReturn(new PageResponse<>(0, 10, 1, 1L, List.of(review)));

        mockMvc.perform(get("/api/v1/admin/reviews/paging")
                        .param("pageNum", "0")
                        .param("pageSize", "10")
                        .param("keyword", "course")
                        .param("status", "PUBLISHED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath("$.data.total_elements").value(1))
                .andExpect(jsonPath("$.data.content[0].content").value("Great course!"))
                .andExpect(jsonPath("$.data.content[0].student.email").value("john.doe@example.com"))
                .andExpect(jsonPath("$.data.content[0].course.title").value("Course Title"))
                .andExpect(jsonPath("$.data.content[0].status").value("PUBLISHED"))
                .andExpect(jsonPath("$.data.content[0].reason").value("Rude"));
    }

    @Test
    void updateReviewStatus_ShouldReturnNoContent_WhenStatusUpdated() throws Exception {
        ReviewStatusPostVM request = new ReviewStatusPostVM(ReviewStatus.UNPUBLISHED, "Spam");

        mockMvc.perform(put("/api/v1/admin/reviews/{id}/status", 1L)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("204"));
        verify(reviewService).updateStatusReview(request, 1L);
    }

    private static ReviewVM review(String content, int ratingStar) {
        return new ReviewVM(
                1L,
                content,
                ratingStar,
                STUDENT,
                Instant.parse("2024-08-29T10:00:00Z"),
                Instant.parse("2024-08-29T10:00:00Z"),
                "PUBLISHED",
                "");
    }
}
