package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.course.model.Course;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.TestPropertySource;

/** The lists that were cached before spec 017 have the duration as text. */
@Import(RedisTestConfig.class)
@TestPropertySource(properties = "spring.cache.type=redis")
class OldCachedDurationTest extends CourseApiTest {

    private static final int ENOUGH_FOR_BEST_SELLERS = 200;
    private static final String NEW_DURATION = "\"totalDurationCourse\":125";
    private static final String OLD_DURATION = "\"totalDurationCourse\":\"2 phút 5 giây\"";

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Test
    void oldTextIsReplacedByTheSeconds() throws Exception {
        sell(courseId, ENOUGH_FOR_BEST_SELLERS);
        expectSeconds();
        Set<String> keys = redisTemplate.keys("*");
        assertThat(keys).hasSize(3);
        for (String key : keys) {
            String saved = cached(key);
            assertThat(saved).contains(NEW_DURATION);
            redisTemplate.opsForValue().set(key, saved.replace(NEW_DURATION, OLD_DURATION));
        }

        expectSeconds();

        assertThat(keys).allSatisfy(key -> assertThat(cached(key)).contains(NEW_DURATION));
    }

    private String cached(String key) {
        return redisTemplate.opsForValue().get(key);
    }

    private void expectSeconds() throws Exception {
        String category = transaction.execute(
                _ -> entityManager.find(Course.class, courseId).getCategory().getName());
        mockMvc.perform(get("/api/v1/courses/search").param("categoryName", category))
                .andExpect(jsonPath("$.data.content[0].total_duration_course").value(125));
        mockMvc.perform(get("/api/v1/courses/category/{name}", category))
                .andExpect(jsonPath("$.data[0].total_duration_course").value(125));
        mockMvc.perform(get("/api/v1/orders/beseller-courses"))
                .andExpect(jsonPath("$.data[?(@.id == %d)].total_duration_course".formatted(courseId))
                        .value(125));
    }
}
