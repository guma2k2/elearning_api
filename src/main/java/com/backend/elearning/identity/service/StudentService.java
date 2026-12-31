package com.backend.elearning.identity.service;

import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.StudentListGetVM;
import com.backend.elearning.identity.model.StudentPutVM;
import com.backend.elearning.identity.model.UserVm;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface StudentService {
    PageResponse<StudentListGetVM> getStudents(int pageNum, int pageSize, String keyword);

    void updateStatusStudent(boolean status, Long studentId);

    UserVm updateProfileStudent(StudentPutVM studentPutVM);

    Optional<Student> findEntityByEmail(String email);

    /** Other callers of this method wait until the current transaction ends. */
    Optional<Student> findEntityByEmailForUpdate(String email);

    /** Other callers of this method wait until the current transaction ends. */
    Optional<Student> findEntityByIdForUpdate(Long id);

    Optional<Student> findEntityById(Long id);

    /** Returns the current emails by student id. */
    Map<Long, String> findEmails(Collection<Long> ids);

    /** Only accounts with a verified email. */
    long findTotalStudents();

    /** Returns the ids that match the pattern in the photos. */
    Set<UUID> findMediaIds(String pattern);
}
