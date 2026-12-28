package com.backend.elearning.identity.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.common.security.JWTUtil;
import com.backend.elearning.common.security.TokenSessions;
import com.backend.elearning.course.controller.UserProfileController;
import com.backend.elearning.course.service.CourseService;
import com.backend.elearning.identity.model.EGender;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.UserGetDetailVm;
import com.backend.elearning.identity.model.UserListGetVM;
import com.backend.elearning.identity.model.UserPostVm;
import com.backend.elearning.identity.model.UserPutVm;
import com.backend.elearning.identity.model.UserVm;
import com.backend.elearning.identity.service.StaffAccountService;
import com.backend.elearning.identity.service.UserService;
import java.util.Collections;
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
        controllers = {UserController.class, UserProfileController.class},
        excludeAutoConfiguration = {UserDetailsServiceAutoConfiguration.class, SecurityAutoConfiguration.class})
public class UserControllerTest {

    @MockitoBean
    private JWTUtil jwtUtil;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @MockitoBean
    private TokenSessions tokenSessions;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private StaffAccountService staffAccountService;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private CourseService courseService;

    @Test
    void getUser_ShouldReturnPagedUsers_WhenValidParams() throws Exception {
        // Given
        int pageNum = 1;
        int pageSize = 10;
        String keyword = "test";
        PageResponse<UserListGetVM> pageResponse = new PageResponse<>(
                pageNum,
                pageSize,
                1,
                1L,
                Collections.singletonList(new UserListGetVM(
                        1L, "test@example.com", "Doe", "John", "Male", true, "photoURL", "01/01/1990", "USER", true)));

        when(userService.getUsers(pageNum, pageSize, keyword)).thenReturn(pageResponse);

        // When & Then
        mockMvc.perform(get("/api/v1/admin/users/paging")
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
                .andExpect(jsonPath("$.data.content[0].photo_url").value("photoURL"))
                .andExpect(jsonPath("$.data.content[0].date_of_birth").value("01/01/1990"))
                .andExpect(jsonPath("$.data.content[0].mfa_enabled").value(true))
                .andExpect(jsonPath("$.data.content[0].role").value("USER"));
    }

    @Test
    void create_ShouldReturnCreatedUser_WhenValidInput() throws Exception {
        // Given
        UserPostVm userPostVm = new UserPostVm(
                "new@example.com",
                "Jane",
                "Doe",
                "password123",
                EGender.FEMALE,
                true,
                "photoURL",
                2,
                2,
                1992,
                ERole.ROLE_STUDENT);
        UserVm createdUser = new UserVm(
                1L, "new@example.com", "Jane", "Doe", "Female", true, "photoURL", "02/02/1992", "USER", null, "en");

        when(userService.create(userPostVm)).thenReturn(createdUser);

        // When & Then
        mockMvc.perform(post("/api/v1/admin/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(userPostVm)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(1))
                .andExpect(jsonPath("$.data.email").value("new@example.com"))
                .andExpect(jsonPath("$.data.first_name").value("Jane"))
                .andExpect(jsonPath("$.data.last_name").value("Doe"))
                .andExpect(jsonPath("$.data.gender").value("Female"))
                .andExpect(jsonPath("$.data.active").value(true))
                .andExpect(jsonPath("$.data.photo_url").value("photoURL"))
                .andExpect(jsonPath("$.data.date_of_birth").value("02/02/1992"))
                .andExpect(jsonPath("$.data.role").value("USER"));
    }

    @Test
    void update_ShouldReturnUpdatedUser_WhenValidInput() throws Exception {
        // Given
        Long userId = 1L;
        UserPutVm userPutVm = new UserPutVm(
                userId,
                "updated@example.com",
                "Janet",
                "Doe",
                "newpassword123",
                EGender.FEMALE,
                true,
                "newPhotoURL",
                3,
                3,
                1993,
                ERole.ROLE_STUDENT,
                null,
                null);
        UserVm updatedUser = new UserVm(
                userId,
                "updated@example.com",
                "Janet",
                "Doe",
                "FEMALE",
                true,
                "newPhotoURL",
                "03/03/1993",
                "ROLE_STUDENT",
                null,
                "en");

        when(staffAccountService.update(userPutVm, userId)).thenReturn(updatedUser);

        // When & Then
        mockMvc.perform(put("/api/v1/admin/users/{id}", userId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(userPutVm)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(userId))
                .andExpect(jsonPath("$.data.email").value("updated@example.com"))
                .andExpect(jsonPath("$.data.first_name").value("Janet"))
                .andExpect(jsonPath("$.data.last_name").value("Doe"))
                .andExpect(jsonPath("$.data.gender").value("FEMALE"))
                .andExpect(jsonPath("$.data.active").value(true))
                .andExpect(jsonPath("$.data.photo_url").value("newPhotoURL"))
                .andExpect(jsonPath("$.data.date_of_birth").value("03/03/1993"))
                .andExpect(jsonPath("$.data.role").value("ROLE_STUDENT"));
    }

    @Test
    void delete_ShouldReturnNoContent_WhenUserDeleted() throws Exception {
        // Given
        Long userId = 1L;

        // When & Then
        mockMvc.perform(delete("/api/v1/admin/users/{id}", userId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("204"));
        verify(userService).delete(userId);
    }

    @Test
    void testGetUserProfile_WithEmptyCourses() throws Exception {
        // Given
        Long userId = 1L;

        // Create UserGetDetailVm object with empty courses
        UserGetDetailVm userGetDetailVm = new UserGetDetailVm();
        userGetDetailVm.setId(userId);
        userGetDetailVm.setEmail("test@example.com");
        userGetDetailVm.setFirstName("John");
        userGetDetailVm.setLastName("Doe");
        userGetDetailVm.setFullName("John Doe");
        userGetDetailVm.setHeadline("Software Developer");
        userGetDetailVm.setGender("male");
        userGetDetailVm.setActive(true);
        userGetDetailVm.setPhoto("photo_url");
        userGetDetailVm.setDateOfBirth("01-01-1990");
        userGetDetailVm.setRole("USER");
        userGetDetailVm.setNumberOfReview(10);
        userGetDetailVm.setNumberOfStudent(50);
        userGetDetailVm.setCourses(Collections.emptyList());

        // Mock the behavior of userService and courseService
        when(userService.getUserProfile(userId)).thenReturn(userGetDetailVm);
        when(courseService.getByUserId(userId)).thenReturn(Collections.emptyList());

        // When
        ResultActions resultActions =
                mockMvc.perform(get("/api/v1/users/{id}", userId).contentType(MediaType.APPLICATION_JSON));

        // Then
        resultActions
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(userGetDetailVm.getId()))
                .andExpect(jsonPath("$.data.email").value(userGetDetailVm.getEmail()))
                .andExpect(jsonPath("$.data.first_name").value(userGetDetailVm.getFirstName()))
                .andExpect(jsonPath("$.data.last_name").value(userGetDetailVm.getLastName()))
                .andExpect(jsonPath("$.data.full_name").value(userGetDetailVm.getFullName()))
                .andExpect(jsonPath("$.data.headline").value(userGetDetailVm.getHeadline()))
                .andExpect(jsonPath("$.data.gender").value(userGetDetailVm.getGender()))
                .andExpect(jsonPath("$.data.active").value(userGetDetailVm.isActive()))
                .andExpect(jsonPath("$.data.photo").value(userGetDetailVm.getPhoto()))
                .andExpect(jsonPath("$.data.date_of_birth").value(userGetDetailVm.getDateOfBirth()))
                .andExpect(jsonPath("$.data.role").value(userGetDetailVm.getRole()))
                .andExpect(jsonPath("$.data.number_of_review").value(userGetDetailVm.getNumberOfReview()))
                .andExpect(jsonPath("$.data.number_of_student").value(userGetDetailVm.getNumberOfStudent()))
                .andExpect(jsonPath("$.data.courses").isEmpty());
    }
}
