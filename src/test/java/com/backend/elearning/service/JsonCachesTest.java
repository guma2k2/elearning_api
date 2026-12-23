package com.backend.elearning.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.backend.elearning.common.config.JsonCaches;
import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.course.model.CategoryGetVM;
import com.backend.elearning.course.model.CategoryListGetVM;
import com.backend.elearning.course.model.CategoryVM;
import com.backend.elearning.course.model.CourseListGetVM;
import com.backend.elearning.course.model.TopicVM;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import tools.jackson.core.type.TypeReference;

class JsonCachesTest {

    private static final CourseListGetVM COURSE = new CourseListGetVM(
            1L,
            "Java",
            "Headline",
            "Beginner",
            "java",
            "1 giờ 5 phút",
            3,
            4.5,
            2,
            "image",
            100L,
            100L,
            false,
            "Teacher");

    @Test
    void cachedValuesSurviveARoundTrip() {
        CategoryVM child = new CategoryVM(2, "Web", "Description", true, "", "", 1);

        assertRoundTrip(
                new TypeReference<List<CategoryListGetVM>>() {},
                List.of(new CategoryListGetVM(1, "IT", "Description", true, List.of(child))));
        assertRoundTrip(
                new TypeReference<CategoryGetVM>() {},
                new CategoryGetVM(1, "IT", -1, List.of(new CategoryGetVM(2, "Web", 1, List.of()))));
        assertRoundTrip(
                new TypeReference<List<TopicVM>>() {},
                List.of(new TopicVM(1, "Java", "Description", true, List.of("IT"), "", "")));
        assertRoundTrip(new TypeReference<List<CourseListGetVM>>() {}, List.of(COURSE));
        assertRoundTrip(
                new TypeReference<PageResponse<CourseListGetVM>>() {},
                new PageResponse<>(0, 10, 1, 1, List.of(COURSE)));
    }

    private void assertRoundTrip(TypeReference<?> type, Object value) {
        JacksonJsonRedisSerializer<Object> serializer = JsonCaches.serializer(type);

        assertThat(serializer.deserialize(serializer.serialize(value))).isEqualTo(value);
    }
}
