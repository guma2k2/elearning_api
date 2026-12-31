package com.backend.elearning.identity.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.identity.model.EGender;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.StudentListGetVM;
import com.backend.elearning.identity.model.StudentPutVM;
import com.backend.elearning.identity.model.UserVm;
import com.backend.elearning.identity.service.LoginSessionService;
import com.backend.elearning.identity.service.StudentService;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StudentServiceImpl implements StudentService {

    private final StudentRepository studentRepository;
    private final LoginSessionService loginSessionService;

    public StudentServiceImpl(StudentRepository studentRepository, LoginSessionService loginSessionService) {
        this.studentRepository = studentRepository;
        this.loginSessionService = loginSessionService;
    }

    @Override
    public PageResponse<StudentListGetVM> getStudents(int pageNum, int pageSize, String keyword) {
        Pageable pageable = PageRequest.of(pageNum, pageSize, Sort.by(Sort.Direction.DESC, "id"));
        Page<Student> studentPage = keyword != null
                ? studentRepository.findAllWithKeyword(pageable, keyword)
                : studentRepository.findAll(pageable);
        List<Student> students = studentPage.getContent();
        List<StudentListGetVM> studentListGetVMS = students.stream()
                .map((student) -> StudentListGetVM.fromModelStudent(student))
                .toList();
        return new PageResponse<>(
                pageNum, pageSize, studentPage.getTotalPages(), studentPage.getTotalElements(), studentListGetVMS);
    }

    @Override
    @Transactional
    public void updateStatusStudent(boolean status, Long studentId) {
        if (studentRepository.updateStatusStudent(status, studentId) == 0) {
            throw new ApplicationException(ErrorCode.STUDENT_NOT_FOUND, studentId);
        }
        if (!status) {
            loginSessionService.endAllOfStudent(studentId);
        }
    }

    @Override
    @Transactional
    public UserVm updateProfileStudent(StudentPutVM studentPutVM) {
        if (studentPutVM.email() != null || studentPutVM.password() != null) {
            throw new ApplicationException(ErrorCode.BAD_REQUEST);
        }
        // The same error as for another student's profile, so callers cannot find out which ids exist.
        Student student = studentRepository
                .findByIdForUpdate(studentPutVM.id())
                .orElseThrow(() -> new ApplicationException(ErrorCode.UNAUTHORIZED));
        SecurityUtils.requireCurrentUser(student.getEmail());
        if (studentPutVM.firstName() != null) {
            student.setFirstName(studentPutVM.firstName());
        }
        if (studentPutVM.lastName() != null) {
            student.setLastName(studentPutVM.lastName());
        }
        if (studentPutVM.gender() != null) {
            student.setGender(EGender.valueOf(studentPutVM.gender()));
        }
        if (studentPutVM.day() != null) {
            student.setDateOfBirth(LocalDate.of(studentPutVM.year(), studentPutVM.month(), studentPutVM.day()));
        }
        if (studentPutVM.photo() != null
                && !studentPutVM.photo().isEmpty()
                && !studentPutVM.photo().isBlank()) {
            student.setPhoto(studentPutVM.photo());
        }
        if (studentPutVM.timezone() != null) {
            student.setTimezone(studentPutVM.timezone());
        }
        if (studentPutVM.language() != null) {
            student.setLanguage(Locale.forLanguageTag(studentPutVM.language()));
        }
        // update
        studentRepository.saveAndFlush(student);
        return UserVm.fromModelStudent(student);
    }

    @Override
    public Optional<Student> findEntityByEmail(String email) {
        return studentRepository.findByEmail(email);
    }

    @Override
    @Transactional
    public Optional<Student> findEntityByEmailForUpdate(String email) {
        return studentRepository.findByEmailForUpdate(email);
    }

    @Override
    public Map<Long, String> findEmails(Collection<Long> ids) {
        return studentRepository.findAllById(ids).stream().collect(Collectors.toMap(Student::getId, Student::getEmail));
    }

    @Override
    @Transactional
    public Optional<Student> findEntityByIdForUpdate(Long id) {
        return studentRepository.findByIdForUpdate(id);
    }

    @Override
    public Optional<Student> findEntityById(Long id) {
        return studentRepository.findById(id);
    }

    @Override
    public long findTotalStudents() {
        return studentRepository.findTotalStudents();
    }

    @Override
    @Transactional(readOnly = true)
    public Set<UUID> findMediaIds(String pattern) {
        return studentRepository.findMediaIds(pattern);
    }
}
