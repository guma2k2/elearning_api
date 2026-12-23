package com.backend.elearning.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.backend.elearning.TestConfig;
import com.backend.elearning.identity.internal.UserRepository;
import com.backend.elearning.identity.model.User;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

@DataJpaTest
@Import({TestConfig.class})
public class UserRepositoryTest {

    @Autowired
    private UserRepository userRepository;

    @Test
    void testCountByExistedEmail_WithExistingEmail() {
        // Given
        User user1 = new User();
        user1.setEmail("user1@example.com");
        userRepository.saveAndFlush(user1);

        User user2 = new User();
        user2.setEmail("user2@example.com");
        userRepository.saveAndFlush(user2);

        String email = "user1@example.com";
        Long id = null;

        // When
        Long count = userRepository.countByExistedEmail(email, id);

        // Then
        assertEquals(1L, count); // Expect 1 since user1@example.com exists
    }

    @Test
    void testCountByExistedEmail_WithSameUserId() {
        // Given
        User user = new User();
        user.setEmail("user1@example.com");
        userRepository.saveAndFlush(user);

        // When
        Long count = userRepository.countByExistedEmail(user.getEmail(), user.getId());

        // Then
        assertEquals(0L, count); // Expect 0 since it's the same user ID
    }

    @Test
    void testFindAllCustom_WithKeyword() {
        // Given

        User user1 = new User();
        user1.setEmail("user1@example.com");
        userRepository.saveAndFlush(user1);

        User user2 = new User();
        user2.setEmail("user2@example.com");
        userRepository.saveAndFlush(user2);

        String keyword = "user";
        Pageable pageable = PageRequest.of(0, 10);

        // When
        Page<User> result = userRepository.findAllCustom(pageable, keyword);

        // Then
        assertEquals(2, result.getTotalElements()); // Expect 2 since both users contain "user" in their email
    }

    @Test
    void testFindAllCustom_WithNoMatchKeyword() {
        // Given
        User user1 = new User();
        user1.setEmail("user1@example.com");
        userRepository.saveAndFlush(user1);

        User user2 = new User();
        user2.setEmail("user2@example.com");
        userRepository.saveAndFlush(user2);
        String keyword = "nonexistent";
        Pageable pageable = PageRequest.of(0, 10);

        // When
        Page<User> result = userRepository.findAllCustom(pageable, keyword);

        // Then
        assertEquals(0, result.getTotalElements()); // Expect 0 since no user email matches "nonexistent"
    }

    @Test
    void testFindByIdCustom_WithExistingUser() {
        User user1 = new User();
        user1.setEmail("user1@example.com");
        User savedUser = userRepository.save(user1); // Save and get the assigned ID
        Long id = savedUser.getId();

        // When
        Optional<User> result = userRepository.findByIdCustom(id);

        // Then
        assertTrue(result.isPresent(), "User should be present for the given ID");
    }

    @Test
    void testFindByIdCustom_WithNonExistingUser() {
        // Given

        Long id = 999L;

        // When
        Optional<User> result = userRepository.findByIdCustom(id);

        // Then
        assertFalse(result.isPresent()); // Expect false since no user with ID 999 exists
    }
}
