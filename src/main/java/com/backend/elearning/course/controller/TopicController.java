package com.backend.elearning.course.controller;

import com.backend.elearning.common.constant.Constants;
import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.course.model.TopicPostVM;
import com.backend.elearning.course.model.TopicVM;
import com.backend.elearning.course.service.TopicService;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class TopicController {
    private final TopicService topicService;

    public TopicController(TopicService topicService) {
        this.topicService = topicService;
    }

    @GetMapping("/topics/{id}")
    public ResponseEntity<ApiResponse<TopicVM>> getTopicById(@PathVariable("id") Integer topicId) {
        TopicVM topicVM = topicService.getTopicById(topicId);
        return ResponseEntity.ok(ApiResponse.success(topicVM));
    }

    @GetMapping("/topics/category/{id}")
    public ResponseEntity<ApiResponse<List<TopicVM>>> getTopicsByCategoryId(@PathVariable("id") Integer categoryId) {
        List<TopicVM> topics = topicService.getTopicsByCategoryId(categoryId);
        return ResponseEntity.ok(ApiResponse.success(topics));
    }

    @GetMapping("/admin/topics/paging")
    public ResponseEntity<ApiResponse<PageResponse<TopicVM>>> getPageableTopic(
            @RequestParam(value = "pageNum", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_NUMBER) int pageNum,
            @RequestParam(value = "pageSize", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_SIZE) int pageSize,
            @RequestParam(value = "keyword", required = false) String keyword) {

        PageResponse<TopicVM> pageableTopics = topicService.getPageableTopics(pageNum, pageSize, keyword);
        return ResponseEntity.ok(ApiResponse.success(pageableTopics));
    }

    @PostMapping("/admin/topics")
    public ResponseEntity<ApiResponse<TopicVM>> create(@RequestBody TopicPostVM topicPostVM) {
        TopicVM topicVM = topicService.create(topicPostVM);
        return ResponseEntity.ok(ApiResponse.success(topicVM));
    }

    @PutMapping("/admin/topics/{id}")
    public ResponseEntity<ApiResponse<TopicVM>> update(
            @RequestBody TopicPostVM topicPostVM, @PathVariable("id") Integer id) {
        topicService.update(topicPostVM, id);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }

    @DeleteMapping("/admin/topics/{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable("id") Integer id) {
        topicService.delete(id);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }
}
