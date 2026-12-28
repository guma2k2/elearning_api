package com.backend.elearning.course.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.common.security.JWTUtil;
import com.backend.elearning.common.security.TokenSessions;
import com.backend.elearning.course.model.CategoryPostVM;
import com.backend.elearning.course.model.CategoryVM;
import com.backend.elearning.course.service.CategoryService;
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
        controllers = CategoryController.class,
        excludeAutoConfiguration = {UserDetailsServiceAutoConfiguration.class, SecurityAutoConfiguration.class})
public class CategoryControllerTest {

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
    private CategoryService categoryService;

    @Test
    void getPageableCategory_ShouldReturnPageableDataOfCategoryVM_WhenDataIsAvailable() throws Exception {
        // Given
        int pageNum = 1;
        int pageSize = 10;
        String keyword = "test";

        List<CategoryVM> categories = List.of(
                new CategoryVM(
                        1,
                        "Category 1",
                        "Description 1",
                        true,
                        Instant.parse("2024-08-01T12:00:00Z"),
                        Instant.parse("2024-08-01T12:00:00Z"),
                        0),
                new CategoryVM(
                        2,
                        "Category 2",
                        "Description 2",
                        false,
                        Instant.parse("2024-08-01T12:00:00Z"),
                        Instant.parse("2024-08-01T12:00:00Z"),
                        1));
        PageResponse<CategoryVM> pageResponse = new PageResponse<>(pageNum, pageSize, 1, 2L, categories);

        when(categoryService.getPageableCategories(pageNum, pageSize, keyword)).thenReturn(pageResponse);

        // When & Then
        mockMvc.perform(get("/api/v1/admin/category/paging")
                        .param("pageNum", String.valueOf(pageNum))
                        .param("pageSize", String.valueOf(pageSize))
                        .param("keyword", keyword)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath("$.data.total_elements").value(pageResponse.totalElements()))
                .andExpect(jsonPath("$.data.page_number").value(pageResponse.pageNumber()))
                .andExpect(jsonPath("$.data.page_size").value(pageResponse.pageSize()))
                .andExpect(jsonPath("$.data.total_pages").value(pageResponse.totalPages()))
                .andExpect(
                        jsonPath("$.data.content[0].id").value(categories.get(0).id()))
                .andExpect(jsonPath("$.data.content[0].name")
                        .value(categories.get(0).name()))
                .andExpect(jsonPath("$.data.content[0].description")
                        .value(categories.get(0).description()))
                .andExpect(jsonPath("$.data.content[0].is_publish")
                        .value(categories.get(0).isPublish()))
                .andExpect(jsonPath("$.data.content[0].created_at")
                        .value(categories.get(0).createdAt().toString()))
                .andExpect(jsonPath("$.data.content[0].updated_at")
                        .value(categories.get(0).updatedAt().toString()))
                .andExpect(jsonPath("$.data.content[0].parent_id")
                        .value(categories.get(0).parentId()))
                .andExpect(
                        jsonPath("$.data.content[1].id").value(categories.get(1).id()))
                .andExpect(jsonPath("$.data.content[1].name")
                        .value(categories.get(1).name()))
                .andExpect(jsonPath("$.data.content[1].description")
                        .value(categories.get(1).description()))
                .andExpect(jsonPath("$.data.content[1].is_publish")
                        .value(categories.get(1).isPublish()))
                .andExpect(jsonPath("$.data.content[1].created_at")
                        .value(categories.get(1).createdAt().toString()))
                .andExpect(jsonPath("$.data.content[1].updated_at")
                        .value(categories.get(1).updatedAt().toString()))
                .andExpect(jsonPath("$.data.content[1].parent_id")
                        .value(categories.get(1).parentId()));
    }

    @Test
    void create_ShouldReturnCreatedCategoryVM_WhenCategoryIsCreated() throws Exception {
        // Given
        CategoryPostVM categoryPostVM = new CategoryPostVM(null, "New Category", "New Description", true, null);
        CategoryVM categoryVM = new CategoryVM(
                1,
                "New Category",
                "New Description",
                true,
                Instant.parse("2024-08-01T12:00:00Z"),
                Instant.parse("2024-08-01T12:00:00Z"),
                0);
        when(categoryService.create(any(CategoryPostVM.class))).thenReturn(categoryVM);

        // When & Then
        mockMvc.perform(post("/api/v1/admin/category")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(categoryPostVM)))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.data.id").value(categoryVM.id()))
                .andExpect(jsonPath("$.data.name").value(categoryVM.name()))
                .andExpect(jsonPath("$.data.description").value(categoryVM.description()))
                .andExpect(jsonPath("$.data.is_publish").value(categoryVM.isPublish()))
                .andExpect(jsonPath("$.data.created_at")
                        .value(categoryVM.createdAt().toString()))
                .andExpect(jsonPath("$.data.updated_at")
                        .value(categoryVM.updatedAt().toString()))
                .andExpect(jsonPath("$.data.parent_id").value(categoryVM.parentId()));
    }

    @Test
    void update_ShouldReturnNoContent_WhenCategoryIsUpdated() throws Exception {
        // Given
        Integer categoryId = 1;
        CategoryPostVM categoryPostVM =
                new CategoryPostVM(categoryId, "Updated Category", "Updated Description", false, null);

        // When & Then
        mockMvc.perform(put("/api/v1/admin/category/{id}", categoryId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(categoryPostVM)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("204"));
        verify(categoryService).update(categoryPostVM, categoryId);
    }

    @Test
    void delete_ShouldReturnNoContent_WhenCategoryIsDeleted() throws Exception {
        // Given
        Integer categoryId = 1;

        // When & Then
        mockMvc.perform(delete("/api/v1/admin/category/{id}", categoryId).contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("204"));
        verify(categoryService).delete(categoryId);
    }
}
