package com.backend.elearning.identity.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.language.LanguageProperties;
import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.StaffUserVM;
import com.backend.elearning.identity.model.User;
import com.backend.elearning.identity.model.UserGetDetailVm;
import com.backend.elearning.identity.model.UserListGetVM;
import com.backend.elearning.identity.model.UserPostVm;
import com.backend.elearning.identity.model.UserProfileVM;
import com.backend.elearning.identity.model.UserPutVm;
import com.backend.elearning.identity.model.UserVm;
import com.backend.elearning.identity.service.LoginSessionService;
import com.backend.elearning.identity.service.PasswordPolicyService;
import com.backend.elearning.identity.service.UserService;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final StaffEmails staffEmails;
    private final PasswordEncoder passwordEncoder;
    private final LoginSessionService loginSessionService;
    private final PasswordPolicyService passwordPolicyService;
    private final LanguageProperties languages;
    private static final String sortBy = "updatedAt";

    public UserServiceImpl(
            UserRepository userRepository,
            StaffEmails staffEmails,
            PasswordEncoder passwordEncoder,
            LoginSessionService loginSessionService,
            PasswordPolicyService passwordPolicyService,
            LanguageProperties languages) {
        this.userRepository = userRepository;
        this.staffEmails = staffEmails;
        this.passwordEncoder = passwordEncoder;
        this.loginSessionService = loginSessionService;
        this.passwordPolicyService = passwordPolicyService;
        this.languages = languages;
    }

    @Override
    public PageResponse<UserListGetVM> getUsers(int pageNum, int pageSize, String keyword) {
        log.info("received pageNum: {}, pageSize: {}, keyword: {}", pageNum, pageSize, keyword);
        Sort sort = Sort.by(Sort.Direction.DESC, sortBy, "id");
        Pageable pageable = PageRequest.of(pageNum, pageSize, sort);
        Page<User> userPage = userRepository.findAllCustom(pageable, keyword);
        List<User> users = userPage.getContent();
        List<UserListGetVM> userVms =
                users.stream().map(UserListGetVM::fromModel).toList();
        return new PageResponse<>(pageNum, pageSize, userPage.getTotalPages(), userPage.getTotalElements(), userVms);
    }

    @Override
    public StaffUserVM getUser(Long userId) {
        log.info("received userId: {}", userId);
        User user = userRepository
                .findById(userId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.USER_NOT_FOUND, userId));
        UserGetDetailVm detail = new UserGetDetailVm(
                userId,
                user.getEmail(),
                user.getFirstName(),
                user.getLastName(),
                user.getGender().name(),
                user.isActive(),
                user.getPhoto(),
                user.getDateOfBirth().toString(),
                user.getRole().name());
        return new StaffUserVM(detail, user.getTimezone(), user.getLanguage().toLanguageTag());
    }

    @Override
    @Transactional
    public UserVm create(UserPostVm userPostVm) {
        passwordPolicyService.requireAcceptable(userPostVm.password());
        staffEmails.requireUnused(userPostVm.email(), null);
        User user = User.builder()
                .email(userPostVm.email())
                .firstName(userPostVm.firstName())
                .lastName(userPostVm.lastName())
                .active(userPostVm.active())
                .password(passwordEncoder.encode(userPostVm.password()))
                .dateOfBirth(LocalDate.of(userPostVm.year(), userPostVm.month(), userPostVm.day()))
                .photo(userPostVm.photo())
                .role(userPostVm.role())
                .gender(userPostVm.gender())
                // The request comes from the admin, so its language says nothing about this person.
                .language(languages.defaultLanguage())
                .build();
        return UserVm.fromModel(saveWithUniqueEmail(user));
    }

    @Override
    @Transactional
    public UserVm update(UserPutVm userPutVm, Long userId) {
        log.info("received userId: {}", userId);
        User user = userRepository
                .findByIdForUpdate(userId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.USER_NOT_FOUND, userId));
        boolean admin = SecurityUtils.currentUserHasAuthority(ERole.ROLE_ADMIN.name());
        // Not decided by email, which may have changed while this request waited for the lock.
        boolean ownAccount = userId.equals(CurrentStaff.id());
        if (!admin && !ownAccount) {
            throw new ApplicationException(ErrorCode.UNAUTHORIZED);
        }
        String email = userPutVm.email() == null ? user.getEmail() : userPutVm.email();
        boolean emailChanged = !Objects.equals(user.getEmail(), email);
        Optional<String> newPassword =
                Optional.ofNullable(userPutVm.password()).filter(pass -> !pass.isEmpty() && !pass.isBlank());
        // Staff change their own password and email through StaffAccountService, which asks for the current password.
        if (ownAccount && (emailChanged || newPassword.isPresent())) {
            throw new ApplicationException(ErrorCode.BAD_REQUEST);
        }
        if (admin && !userPutVm.active()) {
            requireOtherAccount(userId);
        }
        newPassword.ifPresent(passwordPolicyService::requireAcceptable);
        if (emailChanged) {
            staffEmails.requireUnused(email, userId);
        }
        user.setEmail(email);
        user.setFirstName(userPutVm.firstName());
        user.setLastName(userPutVm.lastName());
        user.setGender(userPutVm.gender());
        if (admin) {
            user.setActive(userPutVm.active());
        }
        user.setDateOfBirth(LocalDate.of(userPutVm.year(), userPutVm.month(), userPutVm.day()));
        Optional.ofNullable(userPutVm.photo())
                .filter(photo -> !photo.isEmpty() && !photo.isBlank())
                .ifPresent(user::setPhoto);

        Optional.ofNullable(userPutVm.timezone()).ifPresent(user::setTimezone);
        Optional.ofNullable(userPutVm.language()).map(Locale::forLanguageTag).ifPresent(user::setLanguage);

        newPassword.ifPresent(pass -> user.setPassword(passwordEncoder.encode(pass)));
        saveWithUniqueEmail(user);
        if (emailChanged || newPassword.isPresent() || !user.isActive()) {
            loginSessionService.endAllOfStaff(userId);
        }
        return UserVm.fromModel(user);
    }

    private User saveWithUniqueEmail(User user) {
        try {
            return userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException _) {
            // Another staff user took the email after it was checked.
            throw new ApplicationException(ErrorCode.USER_EMAIL_DUPLICATED, user.getEmail());
        }
    }

    @Override
    @Transactional
    public void delete(Long userId) {
        log.info("received userId: {}", userId);
        requireOtherAccount(userId);
        User user = userRepository
                .findByIdForUpdate(userId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.USER_NOT_FOUND, userId));
        userRepository.delete(user);
        try {
            userRepository.flush();
        } catch (DataIntegrityViolationException _) {
            // Only the database knows every module that refers to the user.
            throw new ApplicationException(ErrorCode.USER_IN_USE, userId);
        }
    }

    private static void requireOtherAccount(Long userId) {
        if (userId.equals(CurrentStaff.id())) {
            throw new ApplicationException(ErrorCode.OWN_ACCOUNT_NOT_ALLOWED);
        }
    }

    @Override
    public UserProfileVM getById(Long userId) {
        log.info("received userId: {}", userId);
        User user = userRepository
                .findByIdCustom(userId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.USER_NOT_FOUND, userId));
        return UserProfileVM.fromModel(user, 0.0, 0, 0, 0, new ArrayList<>());
    }

    @Override
    public User getByEmail(String email) {
        return userRepository
                .findByEmail(email)
                .orElseThrow(() -> new ApplicationException(ErrorCode.USER_NOT_FOUND, email));
    }

    @Override
    @Transactional
    public User getByEmailForShare(String email) {
        return userRepository
                .findByEmailForShare(email)
                .orElseThrow(() -> new ApplicationException(ErrorCode.USER_NOT_FOUND, email));
    }

    @Override
    public UserGetDetailVm getUserProfile(Long id) {
        log.info("received userId: {}", id);
        User user = userRepository
                .findByIdCustom(id)
                .orElseThrow(() -> new ApplicationException(ErrorCode.USER_NOT_FOUND, id));
        return new UserGetDetailVm(user);
    }

    @Override
    @Transactional
    public void updateStatus(boolean status, Long userId) {
        log.info("received status: {}, userId: {}", status, userId);
        if (!status) {
            requireOtherAccount(userId);
        }
        if (userRepository.updateStatusUser(status, userId) == 0) {
            throw new ApplicationException(ErrorCode.USER_NOT_FOUND, userId);
        }
        if (!status) {
            loginSessionService.endAllOfStaff(userId);
        }
    }

    @Override
    public Optional<User> findEntityByEmail(String email) {
        return userRepository.findByEmail(email);
    }

    @Override
    public Optional<User> findEntityById(Long id) {
        return userRepository.findById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public List<User> findActiveAdmins() {
        return userRepository.findByRoleAndActiveTrue(ERole.ROLE_ADMIN);
    }

    @Override
    @Transactional(readOnly = true)
    public Set<UUID> findMediaIds(String pattern) {
        return userRepository.findMediaIds(pattern);
    }
}
