package com.backend.elearning.course.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.course.model.LecturePostVM;
import com.backend.elearning.course.model.LectureVm;
import com.backend.elearning.course.model.Section;
import com.backend.elearning.course.service.EnrollmentLookup;
import com.backend.elearning.course.service.LectureService;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.media.service.VideoService;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextImpl;

@ExtendWith(MockitoExtension.class)
public class LectureServiceTest {

    @Mock
    private LectureRepository lectureRepository;

    @Mock
    private SectionRepository sectionRepository;

    @Mock
    private CourseEdits courseEdits;

    @Mock
    private VideoService videoService;

    @Mock
    private EnrollmentLookup enrollmentLookup;

    private LectureService lectureService;

    @BeforeEach
    void beforeEach() {
        lectureService = new LectureServiceImpl(
                lectureRepository, sectionRepository, courseEdits, videoService, enrollmentLookup);
        SecurityContextHolder.setContext(
                new SecurityContextImpl(new TestingAuthenticationToken("admin", null, ERole.ROLE_ADMIN.name())));
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldThrowNotFoundException_whenSectionNotFound() {
        // Given: A LecturePostVM with a sectionId that does not exist in the repository.
        LecturePostVM lecturePostVM =
                new LecturePostVM(1L, "Lecture Title", 1.0f, "Lecture Details", 60, UUID.randomUUID(), 999L);
        when(sectionRepository.findCourseId(lecturePostVM.sectionId())).thenReturn(Optional.empty());

        // When: create is called with the LecturePostVM.
        // Then: A ApplicationException is thrown with the error code SECTION_NOT_FOUND.
        assertThrows(ApplicationException.class, () -> lectureService.create(lecturePostVM));
    }

    @Test
    void shouldCreateLectureSuccessfully_whenValidLecturePostVMProvided() {
        // Given: A valid LecturePostVM with an existing section.
        Section section = new Section();
        LecturePostVM lecturePostVM =
                new LecturePostVM(1L, "Lecture Title", 1.0f, "Lecture Details", 60, UUID.randomUUID(), 1L);
        when(sectionRepository.findCourseId(lecturePostVM.sectionId())).thenReturn(Optional.of(1L));
        when(sectionRepository.findByIdAndDeletedAtIsNull(lecturePostVM.sectionId()))
                .thenReturn(Optional.of(section));
        when(lectureRepository.save(Mockito.any(Lecture.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // When: create is called with the LecturePostVM.
        LectureVm lectureVm = lectureService.create(lecturePostVM);

        // Then: A new Lecture is created and saved in the repository, and a LectureVm is returned.
        assertNotNull(lectureVm);
        assertEquals(lecturePostVM.title(), lectureVm.getTitle());
        verify(lectureRepository).save(Mockito.any(Lecture.class));
    }

    @Test
    void shouldThrowNotFoundException_whenLectureNotFound() {
        // Given: A LecturePostVM and a lectureId that does not exist in the repository.
        LecturePostVM lecturePutVM =
                new LecturePostVM(1L, "Updated Title", 2.0f, "Updated Details", 75, UUID.randomUUID(), 1L);
        when(lectureRepository.findCourseId(lecturePutVM.id())).thenReturn(Optional.empty());

        // When: update is called with the LecturePostVM and the lectureId.
        // Then: A ApplicationException is thrown with the error code LECTURE_NOT_FOUND.
        assertThrows(ApplicationException.class, () -> lectureService.update(lecturePutVM, lecturePutVM.id()));
    }

    @Test
    void shouldThrowBadRequestException_whenSectionIdMismatch() {
        // Given: A LecturePostVM with a different sectionId than the existing lecture's sectionId.
        Section section = new Section();
        section.setId(2L); // Different from the provided sectionId in LecturePostVM
        Lecture lecture = new Lecture();
        lecture.setSection(section);
        LecturePostVM lecturePutVM =
                new LecturePostVM(1L, "Updated Title", 2.0f, "Updated Details", 75, UUID.randomUUID(), 1L);
        when(lectureRepository.findCourseId(lecturePutVM.id())).thenReturn(Optional.of(1L));
        when(lectureRepository.findByIdSection(lecturePutVM.id())).thenReturn(Optional.of(lecture));

        // When: update is called with the LecturePostVM.
        // Then: A ApplicationException is thrown with the error code LECTURE_SECTION_NOT_SAME.
        assertThrows(ApplicationException.class, () -> lectureService.update(lecturePutVM, lecturePutVM.id()));
    }

    @Test
    void shouldUpdateLectureSuccessfully_whenValidLecturePutVMProvided() {
        // Given: A valid LecturePostVM with matching sectionId and an existing lecture.
        Section section = new Section();
        section.setId(1L);
        Lecture lecture = new Lecture();
        lecture.setSection(section);
        LecturePostVM lecturePutVM =
                new LecturePostVM(1L, "Updated Title", 2.0f, "Updated Details", 75, UUID.randomUUID(), 1L);
        when(lectureRepository.findCourseId(lecturePutVM.id())).thenReturn(Optional.of(1L));
        when(lectureRepository.findByIdSection(lecturePutVM.id())).thenReturn(Optional.of(lecture));
        when(lectureRepository.saveAndFlush(Mockito.any(Lecture.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        // When: update is called with the LecturePostVM and the lectureId.
        LectureVm lectureVm = lectureService.update(lecturePutVM, lecturePutVM.id());

        // Then: The lecture is updated with the new details and saved in the repository.
        assertNotNull(lectureVm);
        assertEquals(lecturePutVM.title(), lectureVm.getTitle());
        verify(lectureRepository).saveAndFlush(Mockito.any(Lecture.class));
    }

    @Test
    void shouldDeleteLectureSuccessfully_whenLectureExists() {
        // Given: A lectureId for an existing lecture.
        Lecture lecture = new Lecture();
        when(lectureRepository.findCourseId(1L)).thenReturn(Optional.of(1L));
        when(lectureRepository.findByIdSection(1L)).thenReturn(Optional.of(lecture));

        // When: delete is called with the lectureId.
        lectureService.delete(1L);

        // Then: The lecture is hidden.
        assertNotNull(lecture.getDeletedAt());
    }
}
