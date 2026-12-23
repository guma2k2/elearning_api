package com.backend.elearning.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.backend.elearning.TestConfig;
import com.backend.elearning.course.internal.CourseRepository;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.identity.internal.StudentRepository;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.order.internal.CartRepository;
import com.backend.elearning.order.model.Cart;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;

@DataJpaTest
@Import({TestConfig.class})
public class CartRepositoryTest {

    @Autowired
    private CartRepository underTest;

    @Autowired
    private StudentRepository studentRepository;

    @Autowired
    private CourseRepository courseRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Test
    void existCartByEmailAndCourse() {
        // given
        String email = "thuan@gmail.com";
        Student student = Student.builder()
                .email(email)
                .firstName("firstName")
                .lastName("lastName")
                .password("1234567")
                .build();
        Course course = Course.builder().title("Course title").build();

        studentRepository.saveAndFlush(student);
        courseRepository.saveAndFlush(course);
        Cart cart =
                Cart.builder().buyLater(false).course(course).student(student).build();

        underTest.saveAndFlush(cart);

        // when
        Optional<Cart> cartOptional = underTest.findByEmailAndCourseId(course.getId(), email);

        // then
        assertThat(cartOptional).isNotEmpty();
        assertThat(cartOptional)
                .isPresent()
                .hasValueSatisfying(c -> assertThat(c.isBuyLater()).isEqualTo(false));
    }

    @Test
    void existCartFailByEmailAndCourse() {
        // given
        String otherEmail = "other@gmail.com";
        String email = "thuan@gmail.com";
        Student student = Student.builder()
                .email(email)
                .firstName("firstName")
                .lastName("lastName")
                .password("1234567")
                .build();
        Course course = Course.builder().title("Course title").build();

        studentRepository.saveAndFlush(student);
        courseRepository.saveAndFlush(course);
        Cart cart =
                Cart.builder().buyLater(false).course(course).student(student).build();
        underTest.saveAndFlush(cart);

        // when
        Optional<Cart> cartOptional = underTest.findByEmailAndCourseId(course.getId(), otherEmail);

        // then
        assertThat(cartOptional).isNotPresent();
    }

    @Test
    void canUpdateBuyLaterByCartId() {
        // given
        String email = "thuan@gmail.com";
        boolean expected = true;
        Student student = Student.builder()
                .email(email)
                .firstName("firstName")
                .lastName("lastName")
                .password("1234567")
                .build();
        Course course = Course.builder().title("Course title").build();

        Cart cart =
                Cart.builder().buyLater(false).course(course).student(student).build();
        studentRepository.saveAndFlush(student);
        courseRepository.saveAndFlush(course);
        underTest.saveAndFlush(cart);

        // when
        underTest.updateCartBuyLater(expected, cart.getId());
        underTest.flush();

        // then
        Optional<Cart> cartOptional = underTest.findById(cart.getId());
        assertThat(cartOptional).isPresent().hasValueSatisfying(c -> {
            entityManager.refresh(c);
            assertThat(c.isBuyLater()).isEqualTo(expected);
        });
    }
}
