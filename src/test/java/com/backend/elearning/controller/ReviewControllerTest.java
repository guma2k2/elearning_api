package com.backend.elearning.controller;
import com.backend.elearning.review.controller.ReviewController;
import com.backend.elearning.review.model.Review;
import com.backend.elearning.review.model.ReviewGetListVM;
import com.backend.elearning.review.model.ReviewPostVM;
import com.backend.elearning.review.model.ReviewStatus;
import com.backend.elearning.review.model.ReviewVM;
import com.backend.elearning.review.service.ReviewService;

import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.course.model.CourseGetVM;
import com.backend.elearning.identity.model.UserGetVM;
import com.backend.elearning.common.security.JWTUtil;
import org.springframework.security.core.userdetails.UserDetailsService;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.Collections;

import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(
        controllers = ReviewController.class,
        excludeAutoConfiguration = {
                UserDetailsServiceAutoConfiguration.class, SecurityAutoConfiguration.class
        }
)
public class ReviewControllerTest {

    @MockitoBean
    private JWTUtil jwtUtil;

    @MockitoBean
    private UserDetailsService userDetailsService;


    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    ReviewService reviewService;

    @Autowired
    private ObjectMapper objectMapper;

//    @Test
//    void createReview_ShouldReturnReview_WhenReviewCreated() throws Exception {
//        // Given
//        ReviewPostVM reviewPostVM = new ReviewPostVM(
//                1L, "Great course!", 5
//        );
//
//        UserGetVM userGetVM = new UserGetVM(1L, "John", "Doe", "john.doe@example.com", "photoUrl");
//        ReviewVM reviewVM = new ReviewVM(
//                1L, "Great course!", 5, userGetVM, "2024-08-29T10:00:00Z", "2024-08-29T10:00:00Z", "PUBLISHED"
//        );
//
//        when(reviewService.createReviewForProduct(reviewPostVM)).thenReturn(reviewVM);
//
//        // When & Then
//        mockMvc.perform(post("/api/v1/reviews")
//                        .contentType(MediaType.APPLICATION_JSON)
//                        .content(new ObjectMapper().writeValueAsString(reviewPostVM)))
//                .andExpect(status().isOk())
//                .andExpect(jsonPath("$.data.id").value(1L))
//                .andExpect(jsonPath("$.data.content").value("Great course!"))
//                .andExpect(jsonPath("$.data.rating_star").value(5))
//                .andExpect(jsonPath("$.data.student.id").value(1L))
//                .andExpect(jsonPath("$.data.student.first_name").value("John"))
//                .andExpect(jsonPath("$.data.student.last_name").value("Doe"))
//                .andExpect(jsonPath("$.data.student.email").value("john.doe@example.com"))
//                .andExpect(jsonPath("$.data.student.photo").value("photoUrl"))
//                .andExpect(jsonPath("$.data.created_at").value("2024-08-29T10:00:00Z"))
//                .andExpect(jsonPath("$.data.updated_at").value("2024-08-29T10:00:00Z"))
//                .andExpect(jsonPath("$.status").value(ReviewStatus.PUBLISHED.name()));
//    }
//
//    @Test
//    void updateReview_ShouldReturnUpdatedReview_WhenReviewUpdated() throws Exception {
//        // Given
//        Long reviewId = 1L;
//        ReviewPostVM reviewPostVM = new ReviewPostVM(
//                1L, "Updated review content", 4
//        );
//
//        UserGetVM userGetVM = new UserGetVM(1L, "Jane", "Doe", "jane.doe@example.com", "photoUrl");
//        ReviewVM updatedReviewVM = new ReviewVM(
//                1L, "Updated review content", 4, userGetVM, "2024-08-30T10:00:00Z", "2024-08-30T10:00:00Z", "PUBLISHED"
//        );
//
//        when(reviewService.updateReview(reviewPostVM, reviewId)).thenReturn(updatedReviewVM);
//
//        // When & Then
//        mockMvc.perform(put("/api/v1/reviews/{id}", reviewId)
//                        .contentType(MediaType.APPLICATION_JSON)
//                        .content(new ObjectMapper().writeValueAsString(reviewPostVM)))
//                .andExpect(status().isOk())
//                .andExpect(jsonPath("$.data.id").value(1L))
//                .andExpect(jsonPath("$.data.content").value("Updated review content"))
//                .andExpect(jsonPath("$.data.rating_star").value(4))
//                .andExpect(jsonPath("$.data.student.id").value(1L))
//                .andExpect(jsonPath("$.data.student.first_name").value("Jane"))
//                .andExpect(jsonPath("$.data.student.last_name").value("Doe"))
//                .andExpect(jsonPath("$.data.student.email").value("jane.doe@example.com"))
//                .andExpect(jsonPath("$.data.student.photo").value("photoUrl"))
//                .andExpect(jsonPath("$.data.created_at").value("2024-08-30T10:00:00Z"))
//                .andExpect(jsonPath("$.data.updated_at").value("2024-08-30T10:00:00Z"))
//                .andExpect(jsonPath("$.status").value(ReviewStatus.PUBLISHED.name()));
//    }

//    @Test
//    void getPageableReviews_ShouldReturnPagedReviews_WhenValidParams() throws Exception {
//        // Given
//        int pageNum = 1;
//        int pageSize = 10;
//        String keyword = "course";
//
//        UserGetVM userGetVM = new UserGetVM(1L, "John", "Doe", "john.doe@example.com", "photoUrl");
//        CourseGetVM courseGetVM = new CourseGetVM(
//                1L, "Course Title", "Course Headline", "Course Description", "Beginner", "imageUrl"
//        );
//        ReviewGetListVM reviewGetListVM = new ReviewGetListVM(
//                1L, "Great course!", 5, userGetVM, courseGetVM, "2024-08-29T10:00:00Z", "2024-08-29T10:00:00Z", "PUBLISHED"
//        );
//
//        PageResponse<ReviewGetListVM> PageResponse = new PageResponse<>();
//        PageResponse.setPageNum(pageNum);
//        PageResponse.setPageSize(pageSize);
//        PageResponse.setTotalElements(1L);
//        PageResponse.setTotalPages(1);
//        PageResponse.setContent(Collections.singletonList(reviewGetListVM));
//
//        when(reviewService.getPageableReviews(pageNum, pageSize, ReviewStatus.PUBLISHED)).thenReturn(PageResponse);
//
//        // When & Then
//        mockMvc.perform(get("/api/v1/admin/reviews/paging")
//                        .param("pageNum", keyword, String.valueOf(pageNum))
//                        .param("pageSize", String.valueOf(pageSize))
//                        .param("keyword", keyword))
//                .andExpect(status().isOk())
//                .andExpect(jsonPath("$.data.page_num").value(pageNum))
//                .andExpect(jsonPath("$.data.page_size").value(pageSize))
//                .andExpect(jsonPath("$.data.total_elements").value(1))
//                .andExpect(jsonPath("$.data.total_pages").value(1))
//                .andExpect(jsonPath("$.data.content[0].id").value(1L))
//                .andExpect(jsonPath("$.data.content[0].content").value("Great course!"))
//                .andExpect(jsonPath("$.data.content[0].rating_star").value(5))
//                .andExpect(jsonPath("$.data.content[0].student.id").value(1L))
//                .andExpect(jsonPath("$.data.content[0].student.first_name").value("John"))
//                .andExpect(jsonPath("$.data.content[0].student.last_name").value("Doe"))
//                .andExpect(jsonPath("$.data.content[0].student.email").value("john.doe@example.com"))
//                .andExpect(jsonPath("$.data.content[0].student.photo").value("photoUrl"))
//                .andExpect(jsonPath("$.data.content[0].course.id").value(1L))
//                .andExpect(jsonPath("$.data.content[0].course.title").value("Course Title"))
//                .andExpect(jsonPath("$.data.content[0].course.headline").value("Course Headline"))
//                .andExpect(jsonPath("$.data.content[0].course.description").value("Course Description"))
//                .andExpect(jsonPath("$.data.content[0].course.level").value("Beginner"))
//                .andExpect(jsonPath("$.data.content[0].course.image").value("imageUrl"))
//                .andExpect(jsonPath("$.data.content[0].created_at").value("2024-08-29T10:00:00Z"))
//                .andExpect(jsonPath("$.data.content[0].updated_at").value("2024-08-29T10:00:00Z"))
//                .andExpect(jsonPath("$.data.content[0].status").value(ReviewStatus.PUBLISHED.name()));
//    }

//    @Test
//    void testUpdateReviewStatus() throws Exception {
//        // Given
//        Long reviewId = 1L;
//        boolean status = true;
//
//        // Mock the behavior of reviewService to do nothing (successful update)
//        doNothing().when(reviewService).updateStatusReview(status, reviewId);
//
//        // When
//        ResultActions resultActions = mockMvc.perform(put("/api/v1/admin/reviews/{id}/status/{status}", reviewId, status)
//                .contentType(MediaType.APPLICATION_JSON));
//
//        // Then
//        resultActions.andExpect(status().isOk());
//    }
}
