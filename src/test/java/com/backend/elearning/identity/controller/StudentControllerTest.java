package com.backend.elearning.identity.controller;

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
import com.backend.elearning.identity.model.AuthenticationVm;
import com.backend.elearning.identity.model.ClientDevice;
import com.backend.elearning.identity.model.EmailChangeConfirmVM;
import com.backend.elearning.identity.model.StudentListGetVM;
import com.backend.elearning.identity.model.StudentPutVM;
import com.backend.elearning.identity.model.UserVm;
import com.backend.elearning.identity.service.StudentAccountService;
import com.backend.elearning.identity.service.StudentService;
import java.util.Collections;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.ObjectMapper;

@AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(
        controllers = StudentController.class,
        excludeAutoConfiguration = {UserDetailsServiceAutoConfiguration.class, SecurityAutoConfiguration.class})
public class StudentControllerTest {
    @MockitoBean
    private JWTUtil jwtUtil;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @MockitoBean
    private TokenSessions tokenSessions;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private StudentService studentService;

    @MockitoBean
    private StudentAccountService studentAccountService;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void getStudents_ShouldReturnPagedStudents_WhenValidParams() throws Exception {
        // Given
        int pageNum = 1;
        int pageSize = 10;
        String keyword = "test";

        PageResponse<StudentListGetVM> pageResponse = new PageResponse<>(
                pageNum,
                pageSize,
                1,
                1L,
                Collections.singletonList(new StudentListGetVM(
                        1L, "test@example.com", "Doe", "John", "Male", true, "photoUrl", "1990-01-01", true)));

        when(studentService.getStudents(pageNum, pageSize, keyword)).thenReturn(pageResponse);

        // When & Then
        mockMvc.perform(get("/api/v1/admin/students/paging")
                        .param("pageNum", String.valueOf(pageNum))
                        .param("pageSize", String.valueOf(pageSize))
                        .param("keyword", keyword))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath("$.data.page_number").value(pageNum))
                .andExpect(jsonPath("$.data.page_size").value(pageSize))
                .andExpect(jsonPath("$.data.total_elements").value(1))
                .andExpect(jsonPath("$.data.total_pages").value(1))
                .andExpect(jsonPath("$.data.content[0].id").value(1))
                .andExpect(jsonPath("$.data.content[0].email").value("test@example.com"))
                .andExpect(jsonPath("$.data.content[0].first_name").value("Doe"))
                .andExpect(jsonPath("$.data.content[0].last_name").value("John"))
                .andExpect(jsonPath("$.data.content[0].gender").value("Male"))
                .andExpect(jsonPath("$.data.content[0].active").value(true))
                .andExpect(jsonPath("$.data.content[0].photo").value("photoUrl"))
                .andExpect(jsonPath("$.data.content[0].mfa_enabled").value(true))
                .andExpect(jsonPath("$.data.content[0].date_of_birth").value("1990-01-01"));
    }

    @Test
    void updateStatus_ShouldReturnNoContent_WhenStatusUpdated() throws Exception {
        // Given
        Long studentId = 1L;
        boolean status = true;

        // When & Then
        mockMvc.perform(put("/api/v1/admin/students/{id}/status/{status}", studentId, status))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("204"));
        verify(studentService).updateStatusStudent(status, studentId);
    }

    @Test
    void updateProfile_ShouldReturnUpdatedUserVm_WhenProfileUpdated() throws Exception {
        // Given
        StudentPutVM studentPutVM = new StudentPutVM(1L, null, "John", "Doe", null, "Male", "photoUrl", 1, 1, 1990);
        UserVm updatedUserVm =
                new UserVm(1L, "test@example.com", "John", "Doe", "Male", true, "photoUrl", "1990-01-01", "student");

        when(studentService.updateProfileStudent(studentPutVM)).thenReturn(updatedUserVm);

        // When & Then
        mockMvc.perform(put("/api/v1/students/profile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(studentPutVM)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(1))
                .andExpect(jsonPath("$.data.email").value("test@example.com"))
                .andExpect(jsonPath("$.data.first_name").value("John"))
                .andExpect(jsonPath("$.data.last_name").value("Doe"))
                .andExpect(jsonPath("$.data.gender").value("Male"))
                .andExpect(jsonPath("$.data.active").value(true))
                .andExpect(jsonPath("$.data.photo_url").value("photoUrl"))
                .andExpect(jsonPath("$.data.date_of_birth").value("1990-01-01"))
                .andExpect(jsonPath("$.data.role").value("student"));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{\"new_password\": \"secret-2\"}",
                "{\"current_password\": \"\", \"new_password\": \"secret-2\"}",
                "{\"current_password\": \"secret-1\"}",
                "{\"current_password\": \"secret-1\", \"new_password\": \"      \"}",
                "{\"current_password\": \"secret-1\", \"new_password\": \"12345\"}"
            })
    void changePassword_ShouldRejectMissingOrShortPasswords(String body) throws Exception {
        assertBadRequest(put("/api/v1/students/password"), body);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"new_email\": \" \"}", "{\"new_email\": \"not-an-email\"}"})
    void requestEmailChange_ShouldRejectInvalidEmails(String body) throws Exception {
        assertBadRequest(post("/api/v1/students/email/change-request"), body);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"current_email_code\": \"111111\"}", "{\"new_email_code\": \"222222\"}"})
    void confirmEmailChange_ShouldRequireBothCodes(String body) throws Exception {
        assertBadRequest(put("/api/v1/students/email"), body);
    }

    @Test
    void confirmEmailChange_ShouldReturnTheNewToken() throws Exception {
        when(studentAccountService.confirmEmailChange(
                        new EmailChangeConfirmVM("111111", "222222"), new ClientDevice(null, "127.0.0.1")))
                .thenReturn(new AuthenticationVm("new-token", null));

        mockMvc.perform(put("/api/v1/students/email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"current_email_code\": \"111111\", \"new_email_code\": \"222222\"}"))
                .andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath("$.data.token").value("new-token"));
    }

    private void assertBadRequest(MockHttpServletRequestBuilder request, String body) throws Exception {
        mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("400"))
                .andExpect(jsonPath("$.data").value("bad_request"));
        verifyNoInteractions(studentAccountService);
    }
}
