package com.backend.elearning.course.controller;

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
import com.backend.elearning.course.model.TopicPostVM;
import com.backend.elearning.course.model.TopicVM;
import com.backend.elearning.course.service.TopicService;
import java.util.Arrays;
import java.util.Collections;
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
        controllers = TopicController.class,
        excludeAutoConfiguration = {UserDetailsServiceAutoConfiguration.class, SecurityAutoConfiguration.class})
public class TopicControllerTest {

    @MockitoBean
    private JWTUtil jwtUtil;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @MockitoBean
    private TokenSessions tokenSessions;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TopicService topicService;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void getPageableTopic_ShouldReturnPagedTopics_WhenValidParams() throws Exception {
        // Given
        int pageNum = 1;
        int pageSize = 10;
        String keyword = "test";
        PageResponse<TopicVM> pageResponse = new PageResponse<>(
                pageNum,
                pageSize,
                1,
                1L,
                Collections.singletonList(new TopicVM(
                        1, "Test Topic", "Description", true, List.of("Category1"), "2024-08-29", "2024-08-29")));

        when(topicService.getPageableTopics(pageNum, pageSize, keyword)).thenReturn(pageResponse);

        // When & Then
        mockMvc.perform(get("/api/v1/admin/topics/paging")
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
                .andExpect(jsonPath("$.data.content[0].name").value("Test Topic"))
                .andExpect(jsonPath("$.data.content[0].description").value("Description"))
                .andExpect(jsonPath("$.data.content[0].is_publish").value(true))
                .andExpect(jsonPath("$.data.content[0].categories[0]").value("Category1"))
                .andExpect(jsonPath("$.data.content[0].created_at").value("2024-08-29"))
                .andExpect(jsonPath("$.data.content[0].updated_at").value("2024-08-29"));
    }

    @Test
    void create_ShouldReturnCreatedTopic_WhenValidInput() throws Exception {
        // Given
        TopicPostVM topicPostVM =
                new TopicPostVM(null, "New Topic", "New Description", true, List.of("Category1", "Category2"));
        TopicVM createdTopic = new TopicVM(
                1, "New Topic", "New Description", true, List.of("Category1", "Category2"), "2024-08-29", "2024-08-29");

        when(topicService.create(topicPostVM)).thenReturn(createdTopic);

        // When & Then
        mockMvc.perform(post("/api/v1/admin/topics")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(topicPostVM)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(1))
                .andExpect(jsonPath("$.data.name").value("New Topic"))
                .andExpect(jsonPath("$.data.description").value("New Description"))
                .andExpect(jsonPath("$.data.is_publish").value(true))
                .andExpect(jsonPath("$.data.categories[0]").value("Category1"))
                .andExpect(jsonPath("$.data.categories[1]").value("Category2"))
                .andExpect(jsonPath("$.data.created_at").value("2024-08-29"))
                .andExpect(jsonPath("$.data.updated_at").value("2024-08-29"));
    }

    @Test
    void update_ShouldReturnNoContent_WhenValidInput() throws Exception {
        // Given
        Integer topicId = 1;
        TopicPostVM topicPostVM =
                new TopicPostVM(topicId, "Updated Topic", "Updated Description", false, List.of("Category3"));

        // When & Then
        mockMvc.perform(put("/api/v1/admin/topics/{id}", topicId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(topicPostVM)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("204"));
        verify(topicService).update(topicPostVM, topicId);
    }

    @Test
    void delete_ShouldReturnNoContent_WhenTopicDeleted() throws Exception {
        // Given
        Integer topicId = 1;

        // When & Then
        mockMvc.perform(delete("/api/v1/admin/topics/{id}", topicId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("204"));
        verify(topicService).delete(topicId);
    }

    @Test
    void testGetTopicsByCategoryId_Success() throws Exception {
        // Given
        Integer categoryId = 1;
        List<TopicVM> topics = Arrays.asList(
                new TopicVM(
                        1, "Topic 1", "Description 1", true, Arrays.asList("Category 1"), "2024-09-20", "2024-09-21"),
                new TopicVM(
                        2, "Topic 2", "Description 2", false, Arrays.asList("Category 2"), "2024-09-20", "2024-09-21"));

        // Mock the behavior of topicService to return the list of topics
        when(topicService.getTopicsByCategoryId(categoryId)).thenReturn(topics);

        // When
        ResultActions resultActions = mockMvc.perform(
                get("/api/v1/topics/category/{id}", categoryId).contentType(MediaType.APPLICATION_JSON));

        // Then
        resultActions
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(topics.size()))
                .andExpect(jsonPath("$.data[0].id").value(topics.get(0).id()))
                .andExpect(jsonPath("$.data[0].name").value(topics.get(0).name()))
                .andExpect(jsonPath("$.data[0].description").value(topics.get(0).description()))
                .andExpect(jsonPath("$.data[0].is_publish").value(topics.get(0).isPublish()))
                .andExpect(jsonPath("$.data[0].categories[0]")
                        .value(topics.get(0).categories().get(0)))
                .andExpect(jsonPath("$.data[1].id").value(topics.get(1).id()))
                .andExpect(jsonPath("$.data[1].name").value(topics.get(1).name()))
                .andExpect(jsonPath("$.data[1].description").value(topics.get(1).description()));
    }
}
