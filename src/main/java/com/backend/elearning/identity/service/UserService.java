package com.backend.elearning.identity.service;

import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.identity.model.StaffUserVM;
import com.backend.elearning.identity.model.User;
import com.backend.elearning.identity.model.UserGetDetailVm;
import com.backend.elearning.identity.model.UserListGetVM;
import com.backend.elearning.identity.model.UserPostVm;
import com.backend.elearning.identity.model.UserProfileVM;
import com.backend.elearning.identity.model.UserPutVm;
import com.backend.elearning.identity.model.UserVm;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface UserService {
    PageResponse<UserListGetVM> getUsers(int pageNum, int pageSize, String keyword);

    StaffUserVM getUser(Long userId);

    UserVm create(UserPostVm userPostVm);

    UserVm update(UserPutVm userPutVm, Long userId);

    void delete(Long userId);

    UserProfileVM getById(Long userId);

    User getByEmail(String email);

    /** The user cannot be deleted until the transaction of the caller ends. */
    User getByEmailForShare(String email);

    UserGetDetailVm getUserProfile(Long id);

    void updateStatus(boolean status, Long userId);

    Optional<User> findEntityByEmail(String email);

    Optional<User> findEntityById(Long id);

    List<User> findActiveAdmins();

    /** Returns the ids that match the pattern in the photos and headlines. */
    Set<UUID> findMediaIds(String pattern);
}
