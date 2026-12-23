package com.backend.elearning.course.internal;

import com.backend.elearning.common.config.JsonCaches;
import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.course.model.CategoryGetVM;
import com.backend.elearning.course.model.CategoryListGetVM;
import com.backend.elearning.course.model.CourseListGetVM;
import com.backend.elearning.course.model.TopicVM;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.core.type.TypeReference;

@Configuration
public class CourseCacheConfig {

    public static final String CATEGORY_PARENTS = "category-parents";
    public static final String CATEGORY_BY_NAME = "category-by-name";
    public static final String TOPICS_BY_CATEGORY = "topics-by-category";
    public static final String COURSE_SEARCH = "course-search";
    public static final String COURSES_BY_CATEGORY = "courses-by-category";

    private static final Duration CATALOG_TTL = Duration.ofHours(1);
    private static final Duration COURSE_LIST_TTL = Duration.ofMinutes(5);

    @Bean
    public RedisCacheManagerBuilderCustomizer courseCacheCustomizer() {
        return builder -> {
            JsonCaches.register(
                    builder, CATEGORY_PARENTS, CATALOG_TTL, new TypeReference<List<CategoryListGetVM>>() {});
            JsonCaches.register(builder, CATEGORY_BY_NAME, CATALOG_TTL, new TypeReference<CategoryGetVM>() {});
            JsonCaches.register(builder, TOPICS_BY_CATEGORY, CATALOG_TTL, new TypeReference<List<TopicVM>>() {});
            JsonCaches.register(
                    builder, COURSE_SEARCH, COURSE_LIST_TTL, new TypeReference<PageResponse<CourseListGetVM>>() {});
            JsonCaches.register(
                    builder, COURSES_BY_CATEGORY, COURSE_LIST_TTL, new TypeReference<List<CourseListGetVM>>() {});
        };
    }
}
