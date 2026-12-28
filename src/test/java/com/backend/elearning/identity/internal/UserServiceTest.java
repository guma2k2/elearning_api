package com.backend.elearning.identity.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.language.LanguageProperties;
import com.backend.elearning.identity.model.EGender;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.User;
import com.backend.elearning.identity.model.UserPostVm;
import com.backend.elearning.identity.model.UserPutVm;
import com.backend.elearning.identity.model.UserVm;
import com.backend.elearning.identity.service.LoginSessionService;
import com.backend.elearning.identity.service.PasswordPolicyService;
import com.backend.elearning.identity.service.UserService;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
public class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private LoginSessionService loginSessionService;

    @Mock
    private PasswordPolicyService passwordPolicyService;

    private UserService userService;

    @BeforeEach
    void beforeEach() {
        userService = new UserServiceImpl(
                userRepository,
                passwordEncoder,
                loginSessionService,
                passwordPolicyService,
                new LanguageProperties(Locale.of("vi"), List.of(Locale.ENGLISH, Locale.of("vi"))));
        authenticateAs(9L, ERole.ROLE_ADMIN);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private static void authenticateAs(Long userId, ERole role) {
        User account = User.builder().id(userId).role(role).build();
        SecurityContextHolder.getContext()
                .setAuthentication(new TestingAuthenticationToken(account, null, role.name()));
    }

    @Test
    void getAuthorities_shouldContainOnlyOwnRole() {
        User instructor = User.builder().role(ERole.ROLE_INSTRUCTOR).build();

        assertEquals(List.of(new SimpleGrantedAuthority("ROLE_INSTRUCTOR")), List.copyOf(instructor.getAuthorities()));
    }

    @Test
    void update_shouldKeepRoleAndActive_whenInstructorUpdatesOwnProfile() {
        User instructor = instructor();
        when(userRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(instructor));
        authenticateAs(2L, ERole.ROLE_INSTRUCTOR);

        userService.update(escalatingRequest(), 2L);

        assertEquals("Changed", instructor.getFirstName());
        assertEquals(ERole.ROLE_INSTRUCTOR, instructor.getRole());
        assertTrue(instructor.isActive());
    }

    @Test
    void update_shouldBeRejected_whenInstructorUpdatesAnotherUser() {
        when(userRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(instructor()));
        authenticateAs(3L, ERole.ROLE_INSTRUCTOR);

        ApplicationException ex =
                assertThrows(ApplicationException.class, () -> userService.update(escalatingRequest(), 2L));

        assertEquals(ErrorCode.UNAUTHORIZED, ex.getErrorCode());
        verify(userRepository, never()).save(any());
    }

    private static User instructor() {
        return User.builder()
                .id(2L)
                .email("teacher@example.com")
                .firstName("Original")
                .lastName("Name")
                .gender(EGender.MALE)
                .active(true)
                .role(ERole.ROLE_INSTRUCTOR)
                .build();
    }

    private static UserPutVm escalatingRequest() {
        return new UserPutVm(
                2L,
                "teacher@example.com",
                "Changed",
                "Name",
                null,
                EGender.MALE,
                false,
                null,
                1,
                1,
                1990,
                ERole.ROLE_ADMIN,
                null,
                null);
    }

    @Test
    void createUser_shouldReturnUserVm_whenUserIsCreatedSuccessfully() {
        // given
        UserPostVm userPostVm = new UserPostVm(
                "test@example.com",
                "John",
                "Doe",
                "password123",
                EGender.MALE,
                true,
                "ADMIN",
                15,
                5,
                1990,
                ERole.ROLE_ADMIN);

        User newUser = User.builder()
                .email(userPostVm.email())
                .firstName(userPostVm.firstName())
                .lastName(userPostVm.lastName())
                .active(userPostVm.active())
                .password("encodedPassword") // Assuming the password is encoded
                .photo(userPostVm.photo())
                .role(userPostVm.role())
                .dateOfBirth(LocalDate.of(userPostVm.year(), userPostVm.month(), userPostVm.day()))
                .gender(userPostVm.gender())
                .build();
        User savedUser = User.builder()
                .id(1L) // Assuming the user is saved with an ID of 1
                .email(newUser.getEmail())
                .firstName(newUser.getFirstName())
                .lastName(newUser.getLastName())
                .active(newUser.isActive())
                .dateOfBirth(newUser.getDateOfBirth())
                .password(newUser.getPassword())
                .photo(newUser.getPhoto())
                .role(newUser.getRole())
                .gender(newUser.getGender())
                .build();

        when(userRepository.countByExistedEmail(userPostVm.email(), null)).thenReturn(0L);
        when(passwordEncoder.encode(userPostVm.password())).thenReturn("encodedPassword");
        when(userRepository.saveAndFlush(Mockito.any(User.class))).thenReturn(savedUser);

        // when
        UserVm result = userService.create(userPostVm);

        // then
        assertEquals(savedUser.getId(), result.id());
        assertEquals(savedUser.getEmail(), result.email());
        assertEquals(savedUser.getFirstName(), result.firstName());
        assertEquals(savedUser.getLastName(), result.lastName());
        assertEquals(savedUser.isActive(), result.active());
        verify(userRepository, times(1))
                .saveAndFlush(argThat(user -> user.getLanguage().equals(Locale.of("vi"))));
    }

    @Test
    void createUser_shouldThrowDuplicateException_whenEmailAlreadyExists() {
        // given
        UserPostVm userPostVm = new UserPostVm(
                "test@example.com",
                "John",
                "Doe",
                "password123",
                EGender.MALE,
                true,
                "ADMIN",
                15,
                5,
                1990,
                ERole.ROLE_ADMIN);

        when(userRepository.countByExistedEmail(userPostVm.email(), null)).thenReturn(1L);

        // when & then
        ApplicationException exception = assertThrows(ApplicationException.class, () -> userService.create(userPostVm));

        assertEquals(ErrorCode.USER_EMAIL_DUPLICATED, exception.getErrorCode());
        assertEquals(ErrorCode.USER_EMAIL_DUPLICATED.format(userPostVm.email()), exception.getMessage());
        verify(userRepository, never()).saveAndFlush(any(User.class));
    }

    @Test
    void shouldThrowDuplicateException_whenEmailAlreadyExists() {
        UserPutVm userPutVm = new UserPutVm(
                1L,
                "duplicate@example.com",
                "John",
                "Doe",
                null,
                EGender.MALE,
                true,
                null,
                1,
                1,
                1990,
                ERole.ROLE_STUDENT,
                null,
                null);
        Long userId = 1L;
        when(userRepository.findByIdForUpdate(userId)).thenReturn(Optional.of(new User()));
        when(userRepository.countByExistedEmail(userPutVm.email(), userId)).thenReturn(1L);

        assertThrows(ApplicationException.class, () -> userService.update(userPutVm, userId));
    }

    @Test
    void shouldThrowNotFoundException_whenUserIdNotFound() {
        UserPutVm userPutVm = new UserPutVm(
                1L,
                "newemail@example.com",
                "John",
                "Doe",
                null,
                EGender.MALE,
                true,
                null,
                1,
                1,
                1990,
                ERole.ROLE_STUDENT,
                null,
                null);
        Long userId = 999L;
        when(userRepository.findByIdForUpdate(userId)).thenReturn(Optional.empty());

        assertThrows(ApplicationException.class, () -> userService.update(userPutVm, userId));
    }

    @Test
    void shouldUpdateUserDetails_whenValidUserPutVmAndUserIdProvided() {
        UserPutVm userPutVm = new UserPutVm(
                1L,
                "newemail@example.com",
                "John",
                "Doe",
                null,
                EGender.FEMALE,
                true,
                null,
                1,
                1,
                1990,
                ERole.ROLE_ADMIN,
                null,
                null);
        Long userId = 1L;
        User user = new User();
        when(userRepository.countByExistedEmail(userPutVm.email(), userId)).thenReturn(0L);
        when(userRepository.findByIdForUpdate(userId)).thenReturn(Optional.of(user));

        userService.update(userPutVm, userId);

        assertEquals(userPutVm.email(), user.getEmail());
        assertEquals(userPutVm.firstName(), user.getFirstName());
        assertEquals(userPutVm.lastName(), user.getLastName());
        assertEquals(userPutVm.active(), user.isActive());
        assertEquals(userPutVm.role(), user.getRole());
        assertEquals(LocalDate.of(userPutVm.year(), userPutVm.month(), userPutVm.day()), user.getDateOfBirth());
        verify(userRepository).save(user);
    }

    @Test
    void shouldUpdatePassword_whenPasswordProvided() {
        UserPutVm userPutVm = new UserPutVm(
                1L,
                "newemail@example.com",
                "John",
                "Doe",
                "newpassword",
                EGender.MALE,
                true,
                null,
                1,
                1,
                1990,
                ERole.ROLE_ADMIN,
                null,
                null);
        Long userId = 1L;
        User user = new User();
        when(userRepository.countByExistedEmail(userPutVm.email(), userId)).thenReturn(0L);
        when(userRepository.findByIdForUpdate(userId)).thenReturn(Optional.of(user));
        when(passwordEncoder.encode(userPutVm.password())).thenReturn("encodedPassword");

        userService.update(userPutVm, userId);

        assertEquals("encodedPassword", user.getPassword());
        verify(userRepository).save(user);
    }

    @Test
    void shouldUpdatePhoto_whenPhotoProvided() {
        UserPutVm userPutVm = new UserPutVm(
                1L,
                "newemail@example.com",
                "John",
                "Doe",
                null,
                EGender.MALE,
                true,
                "newphoto.png",
                1,
                1,
                1990,
                ERole.ROLE_ADMIN,
                null,
                null);
        Long userId = 1L;
        User user = new User();
        when(userRepository.countByExistedEmail(userPutVm.email(), userId)).thenReturn(0L);
        when(userRepository.findByIdForUpdate(userId)).thenReturn(Optional.of(user));

        userService.update(userPutVm, userId);

        assertEquals("newphoto.png", user.getPhoto());
        verify(userRepository).save(user);
    }

    @Test
    void shouldThrowNotFoundException_whenDeletingNonExistentUser() {
        Long userId = 999L;
        when(userRepository.findByIdCustom(userId)).thenReturn(Optional.empty());

        assertThrows(ApplicationException.class, () -> userService.delete(userId));
    }

    @Test
    void shouldDeleteUserSuccessfully() {
        Long userId = 1L;
        User user = new User();
        when(userRepository.findByIdCustom(userId)).thenReturn(Optional.of(user));

        userService.delete(userId);

        verify(userRepository).delete(user);
    }
}
