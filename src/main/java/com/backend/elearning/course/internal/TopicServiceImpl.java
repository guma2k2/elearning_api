package com.backend.elearning.course.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.course.model.Category;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.Topic;
import com.backend.elearning.course.model.TopicPostVM;
import com.backend.elearning.course.model.TopicVM;
import com.backend.elearning.course.service.TopicService;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class TopicServiceImpl implements TopicService {

    private final TopicRepository topicRepository;

    private final CategoryRepository categoryRepository;

    private final CourseRepository courseRepository;
    private final String sortBy = "updatedAt";

    public TopicServiceImpl(
            TopicRepository topicRepository, CategoryRepository categoryRepository, CourseRepository courseRepository) {
        this.topicRepository = topicRepository;
        this.categoryRepository = categoryRepository;
        this.courseRepository = courseRepository;
    }

    @Override
    public PageResponse<TopicVM> getPageableTopics(int pageNum, int pageSize, String keyword) {
        log.info("received pageNum: {}, pageSize: {}, keyword: {}", pageNum, pageSize, keyword);
        List<TopicVM> topicVMS = new ArrayList<>();
        Sort sort = Sort.by(sortBy);
        sort.descending();
        Pageable pageable = PageRequest.of(pageNum, pageSize);
        Page<Topic> topicPage = topicRepository.findAllCustom(pageable, keyword);
        List<Topic> topics = topicPage.getContent();
        for (Topic topic : topics) {
            topicVMS.add(TopicVM.fromModel(topic));
        }
        return new PageResponse<>(pageNum, pageSize, topicPage.getTotalPages(), topicPage.getTotalElements(), topicVMS);
    }

    @Override
    @CacheEvict(
            cacheNames = {
                CourseCacheConfig.TOPICS_BY_CATEGORY,
                CourseCacheConfig.COURSE_SEARCH,
                CourseCacheConfig.COURSES_BY_CATEGORY
            },
            allEntries = true)
    public TopicVM create(TopicPostVM topicPostVM) {
        log.info("received topicPostVM: {}", topicPostVM);
        if (topicRepository.countByNameAndId(topicPostVM.name(), null) > 0) {
            throw new ApplicationException(ErrorCode.TOPIC_NAME_DUPLICATED, topicPostVM.name());
        }
        Topic topic = Topic.builder()
                .name(topicPostVM.name())
                .description(topicPostVM.description())
                .publish(topicPostVM.isPublish())
                .build();
        topicRepository.saveAndFlush(topic);
        if (!topicPostVM.categories().isEmpty()) {
            for (String catName : topicPostVM.categories()) {
                Category category = categoryRepository
                        .findByName(catName)
                        .orElseThrow(() -> new ApplicationException(ErrorCode.CATEGORY_NOT_FOUND));
                topic.addCategory(category);
            }
            topicRepository.save(topic);
        }
        return TopicVM.fromModel(topic);
    }

    @Override
    public TopicVM getTopicById(Integer topicId) {
        log.info("receive topicId: {}", topicId);
        Topic topic = topicRepository
                .findByIdReturnCategories(topicId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.TOPIC_NOT_FOUND));
        return TopicVM.fromModel(topic);
    }

    @Override
    @Cacheable(CourseCacheConfig.TOPICS_BY_CATEGORY)
    public List<TopicVM> getTopicsByCategoryId(Integer categoryId) {
        log.info("received categoryId: {}", categoryId);
        Category category = categoryRepository
                .findByIdTopics(categoryId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.CATEGORY_NOT_FOUND, categoryId));
        List<TopicVM> topics =
                category.getTopics().stream().map(TopicVM::fromModel).toList();
        return topics;
    }

    @Override
    @CacheEvict(
            cacheNames = {
                CourseCacheConfig.TOPICS_BY_CATEGORY,
                CourseCacheConfig.COURSE_SEARCH,
                CourseCacheConfig.COURSES_BY_CATEGORY
            },
            allEntries = true)
    public void update(TopicPostVM topicPostVM, Integer topicId) {
        log.info("received topicPostVM :{}, topicId: {}", topicPostVM, topicId);
        if (topicRepository.countByNameAndId(topicPostVM.name(), topicId) > 0) {
            throw new ApplicationException(ErrorCode.TOPIC_NAME_DUPLICATED, topicPostVM.name());
        }
        Topic topic = topicRepository
                .findById(topicId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.TOPIC_NOT_FOUND));
        topic.setName(topicPostVM.name());
        topic.setPublish(topicPostVM.isPublish());
        topic.setDescription(topicPostVM.description());
        Set<Category> newCategories = new HashSet<>(categoryRepository.findAllByNameIn(topicPostVM.categories()));
        topic.setCategories(newCategories);
        log.info(String.valueOf(newCategories.size()));
        topicRepository.save(topic);
    }

    @Override
    @CacheEvict(
            cacheNames = {
                CourseCacheConfig.TOPICS_BY_CATEGORY,
                CourseCacheConfig.COURSE_SEARCH,
                CourseCacheConfig.COURSES_BY_CATEGORY
            },
            allEntries = true)
    public void delete(Integer topicId) {
        Topic topic = topicRepository
                .findByIdReturnCategories(topicId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.TOPIC_NOT_FOUND, topicId));
        if (topic.getCategories().size() > 0) {
            throw new ApplicationException(ErrorCode.TOPIC_HAS_CATEGORIES);
        }
        List<Course> courses = courseRepository.findByTopicId(topicId);
        if (courses.size() > 0) {
            throw new ApplicationException(ErrorCode.TOPIC_HAS_COURSES);
        }
        topicRepository.delete(topic);
    }
}
