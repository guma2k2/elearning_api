package com.backend.elearning.course.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.backend.elearning.common.security.JWTUtil;
import com.backend.elearning.common.security.TokenSessions;
import com.backend.elearning.course.model.SectionPostVM;
import com.backend.elearning.course.model.SectionVM;
import com.backend.elearning.course.service.SectionService;
import java.util.ArrayList;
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
        controllers = SectionController.class,
        excludeAutoConfiguration = {UserDetailsServiceAutoConfiguration.class, SecurityAutoConfiguration.class})
public class SectionControllerTest {

    @MockitoBean
    private JWTUtil jwtUtil;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @MockitoBean
    private TokenSessions tokenSessions;

    @MockitoBean
    private SectionService sectionService;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void createCourse_ShouldReturnCreatedSection_WhenValidInput() throws Exception {
        // Given
        SectionPostVM sectionPostVM = new SectionPostVM(null, "Section 1", 1.0f, "Objective 1", 1L);
        SectionVM sectionVM = new SectionVM(1L, "Section 1", 1.0f, "Objective 1", new ArrayList<>());

        when(sectionService.create(any(SectionPostVM.class))).thenReturn(sectionVM);

        // When & Then
        mockMvc.perform(post("/api/v1/admin/sections")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sectionPostVM)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(sectionVM.id()))
                .andExpect(jsonPath("$.data.title").value(sectionVM.title()))
                .andExpect(jsonPath("$.data.number").value(sectionVM.number()))
                .andExpect(jsonPath("$.data.objective").value(sectionVM.objective()));
    }

    @Test
    void getSectionById_ShouldReturnSection_WhenFound() throws Exception {
        // Given
        Long sectionId = 1L;
        SectionVM sectionVM = new SectionVM(sectionId, "Section 1", 1.0f, "Objective 1", new ArrayList<>());

        when(sectionService.getByIdForStaff(sectionId)).thenReturn(sectionVM);

        // When & Then
        mockMvc.perform(get("/api/v1/admin/sections/{id}", sectionId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(sectionVM.id()))
                .andExpect(jsonPath("$.data.title").value(sectionVM.title()))
                .andExpect(jsonPath("$.data.number").value(sectionVM.number()))
                .andExpect(jsonPath("$.data.objective").value(sectionVM.objective()));
    }

    @Test
    void updateCourse_ShouldReturnUpdatedSection_WhenValidInput() throws Exception {
        // Given
        Long sectionId = 1L;
        SectionPostVM sectionPostVM = new SectionPostVM(sectionId, "Updated Section", 2.0f, "Updated Objective", 1L);
        SectionVM sectionVM = new SectionVM(sectionId, "Updated Section", 2.0f, "Updated Objective", new ArrayList<>());

        when(sectionService.update(any(SectionPostVM.class), eq(sectionId))).thenReturn(sectionVM);

        // When & Then
        mockMvc.perform(put("/api/v1/admin/sections/{id}", sectionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sectionPostVM)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(sectionVM.id()))
                .andExpect(jsonPath("$.data.title").value(sectionVM.title()))
                .andExpect(jsonPath("$.data.number").value(sectionVM.number()))
                .andExpect(jsonPath("$.data.objective").value(sectionVM.objective()));
    }

    @Test
    void deleteSectionById_ShouldReturnNoContent_WhenSectionDeleted() throws Exception {
        // Given
        Long sectionId = 1L;

        // When & Then
        mockMvc.perform(delete("/api/v1/admin/sections/{id}", sectionId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("204"));
        verify(sectionService).delete(sectionId);
    }
}
