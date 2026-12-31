package com.backend.elearning.media.internal;

import com.backend.elearning.identity.service.StudentService;
import com.backend.elearning.identity.service.UserService;
import com.backend.elearning.media.service.MediaUsage;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class AccountMediaUsage implements MediaUsage {

    StudentService studentService;
    UserService userService;

    @Override
    public Set<UUID> findUsedIds() {
        Set<UUID> ids = new HashSet<>();
        ids.addAll(studentService.findMediaIds(ID_PATTERN));
        ids.addAll(userService.findMediaIds(ID_PATTERN));
        return ids;
    }
}
