package com.backend.elearning.course.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.backend.elearning.common.security.JWTUtil;
import com.backend.elearning.common.security.TokenSessions;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.course.model.LecturePostVM;
import com.backend.elearning.course.model.LectureVm;
import com.backend.elearning.course.model.Section;
import com.backend.elearning.course.service.LectureService;
import com.backend.elearning.media.model.StoredMedia;
import java.util.UUID;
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
        controllers = LectureController.class,
        excludeAutoConfiguration = {UserDetailsServiceAutoConfiguration.class, SecurityAutoConfiguration.class})
public class LectureControllerTest {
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
    private LectureService lectureService;

    @Test
    void createCourse_ShouldReturnCreated_WhenLectureIsCreated() throws Exception {
        // Given
        Section section = new Section(); // Mock or create a Section instance
        section.setId(1L); // Set section ID
        LecturePostVM lecturePostVM =
                new LecturePostVM(1L, "Lecture Title", 1.0f, "Lecture Details", 60, UUID.randomUUID(), section.getId());
        Lecture lecture = lecture(lecturePostVM, section);
        LectureVm lectureVm = new LectureVm(lecture);

        when(lectureService.create(any(LecturePostVM.class))).thenReturn(lectureVm);

        // When & Then
        mockMvc.perform(post("/api/v1/admin/lectures")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(lecturePostVM)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value(lectureVm.getTitle()))
                .andExpect(
                        jsonPath("$.data.video_id").value(lectureVm.getVideoId().toString()));
    }

    @Test
    void update_ShouldReturnOk_WhenLectureIsUpdated() throws Exception {
        // Given
        Long lectureId = 1L;
        Section section = new Section();
        section.setId(2L); // Set a different section ID
        LecturePostVM lecturePutVM = new LecturePostVM(
                lectureId,
                "Updated Lecture Title",
                2.0f,
                "Updated Lecture Details",
                90,
                UUID.randomUUID(),
                section.getId());
        Lecture lecture = lecture(lecturePutVM, section);
        LectureVm lectureVm = new LectureVm(lecture);

        when(lectureService.update(any(LecturePostVM.class), eq(lectureId))).thenReturn(lectureVm);

        // When & Then
        mockMvc.perform(put("/api/v1/admin/lectures/{id}", lectureId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(lecturePutVM)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value(lectureVm.getTitle()))
                .andExpect(
                        jsonPath("$.data.video_id").value(lectureVm.getVideoId().toString()));
    }

    private static Lecture lecture(LecturePostVM request, Section section) {
        return Lecture.builder()
                .title(request.title())
                .video(StoredMedia.builder().id(request.video()).build())
                .section(section)
                .build();
    }

    @Test
    void deleteLectureById_ShouldReturnNoContent_WhenLectureIsDeleted() throws Exception {
        // Given
        Long lectureId = 1L;

        // When & Then
        mockMvc.perform(delete("/api/v1/admin/lectures/{id}", lectureId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("204"));
        verify(lectureService).delete(lectureId);
    }
}
