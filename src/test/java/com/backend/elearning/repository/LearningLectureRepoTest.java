package com.backend.elearning.repository;

import com.backend.elearning.TestConfig;
import com.backend.elearning.learning.model.LearningLecture;
import com.backend.elearning.learning.internal.LearningLectureRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import static org.assertj.core.api.AssertionsForClassTypes.assertThat;


@DataJpaTest
@Import({TestConfig.class})
public class LearningLectureRepoTest {

    @Autowired
    private LearningLectureRepository underTest;

    @Test
    public void canFindById () {
        // given
        Long id = 1L;

        LearningLecture learningLecture = LearningLecture.builder().id(id).build();
        underTest.save(learningLecture);
        // when
        var result = underTest.findById(id);
        // then
        assertThat(result).isPresent();
    }
}
