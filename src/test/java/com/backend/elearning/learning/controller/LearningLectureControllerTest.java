package com.backend.elearning.learning.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.backend.elearning.common.security.JWTUtil;
import com.backend.elearning.common.security.TokenSessions;
import com.backend.elearning.learning.model.LearningLecturePostVM;
import com.backend.elearning.learning.model.LectureProgressVM;
import com.backend.elearning.learning.service.LearningLectureService;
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
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.ObjectMapper;

@AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(
        controllers = LearningLectureController.class,
        excludeAutoConfiguration = {UserDetailsServiceAutoConfiguration.class, SecurityAutoConfiguration.class})
public class LearningLectureControllerTest {

    @MockitoBean
    private LearningLectureService learningLectureService;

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

    @Test
    public void testCreateLearningLecture() throws Exception {
        // Given
        LearningLecturePostVM request = new LearningLecturePostVM(1L, 120, true);

        when(learningLectureService.save(request)).thenReturn(new LectureProgressVM(false, 120, 60));

        // When
        String requestBody = objectMapper.writeValueAsString(request);

        // Then
        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/learning-lectures")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath("$.data.finished").value(false))
                .andExpect(jsonPath("$.data.watching_second").value(120))
                .andExpect(jsonPath("$.data.watched_second").value(60));
    }
}
