package com.backend.elearning.course.service;

import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.course.model.TopicPostVM;
import com.backend.elearning.course.model.TopicVM;
import java.util.List;

public interface TopicService {
    PageResponse<TopicVM> getPageableTopics(int pageNum, int pageSize, String keyword);

    TopicVM create(TopicPostVM topicPostVM);

    TopicVM getTopicById(Integer topicId);

    List<TopicVM> getTopicsByCategoryId(Integer categoryId);

    void update(TopicPostVM topicPostVM, Integer topicId);

    void delete(Integer topicId);
}
