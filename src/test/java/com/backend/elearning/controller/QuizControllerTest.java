package com.backend.elearning.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.security.JWTUtil;
import com.backend.elearning.common.util.MessageUtil;
import com.backend.elearning.course.controller.QuizController;
import com.backend.elearning.course.model.Quiz;
import com.backend.elearning.course.model.QuizPostVM;
import com.backend.elearning.course.model.QuizVM;
import com.backend.elearning.course.model.Section;
import com.backend.elearning.course.service.QuizService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.MessageSource;
import org.springframework.context.support.MessageSourceAccessor;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

@AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(
        controllers = QuizController.class,
        excludeAutoConfiguration = {UserDetailsServiceAutoConfiguration.class, SecurityAutoConfiguration.class})
public class QuizControllerTest {

    @MockitoBean
    private JWTUtil jwtUtil;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private QuizService quizService;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    MessageSource messageSource;

    @BeforeEach
    void initMessageUtil() {
        // add a setter or init method in MessageUtil if you don’t have one
        MessageUtil.setAccessor(new MessageSourceAccessor(messageSource));
    }

    @Test
    void createCourse_ShouldReturnCreated_WhenQuizIsCreated() throws Exception {
        // Given
        Section section = new Section(); // Mock or create a Section instance
        section.setId(1L); // Set section ID
        QuizPostVM quizPostVM = new QuizPostVM(1L, "Quiz Title", 1.0f, "Quiz Description", section.getId());
        Quiz quiz = new Quiz(
                quizPostVM, section); // Assuming a constructor exists in Quiz class that accepts QuizPostVM and Section
        QuizVM quizVM = new QuizVM(quiz);

        when(quizService.create(any(QuizPostVM.class))).thenReturn(quizVM);

        // When & Then
        mockMvc.perform(post("/api/v1/admin/quizzes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(quizPostVM)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value(quizVM.getTitle()))
                .andExpect(jsonPath("$.data.description").value(quizVM.getDescription()));
    }

    @Test
    void update_ShouldReturnOk_WhenQuizIsUpdated() throws Exception {
        // Given
        Long quizId = 1L;
        Section section = new Section(); // Mock or create a Section instance
        section.setId(2L); // Set a different section ID
        QuizPostVM quizPostVM =
                new QuizPostVM(quizId, "Updated Quiz Title", 2.0f, "Updated Quiz Description", section.getId());
        Quiz quiz = new Quiz(
                quizPostVM, section); // Assuming a constructor exists in Quiz class that accepts QuizPostVM and Section
        QuizVM quizVM = new QuizVM(quiz);

        when(quizService.update(any(QuizPostVM.class), eq(quizId))).thenReturn(quizVM);

        // When & Then
        mockMvc.perform(put("/api/v1/admin/quizzes/{id}", quizId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(quizPostVM)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value(quizVM.getTitle()))
                .andExpect(jsonPath("$.data.description").value(quizVM.getDescription()));
    }

    @Test
    void deleteQuizById_ShouldReturnNoContent_WhenQuizIsDeleted() throws Exception {
        // Given
        Long quizId = 1L;
        doNothing().when(quizService).delete(quizId);

        // When & Then
        mockMvc.perform(delete("/api/v1/admin/quizzes/{id}", quizId)).andExpect(status().isOk());
    }

    @Test
    void deleteQuizById_ShouldReturnNotFound_WhenQuizNotFound() throws Exception {
        // Given
        Long quizId = 1L;
        String msg = "Quiz with id " + quizId + " not found";

        doThrow(new ApplicationException(ErrorCode.QUIZ_NOT_FOUND, quizId))
                .when(quizService)
                .delete(quizId);

        mockMvc.perform(delete("/api/v1/admin/quizzes/{id}", quizId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("400"))
                .andExpect(jsonPath("$.data").value(ErrorCode.QUIZ_NOT_FOUND.getCode()))
                .andExpect(jsonPath("$.message").value(ErrorCode.QUIZ_NOT_FOUND.format(quizId)));
    }
}
