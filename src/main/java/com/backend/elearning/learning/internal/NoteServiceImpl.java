package com.backend.elearning.learning.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.security.SecurityUtils;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.course.service.EnrollmentLookup;
import com.backend.elearning.course.service.LectureService;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.service.StudentService;
import com.backend.elearning.learning.model.Note;
import com.backend.elearning.learning.model.NotePostVM;
import com.backend.elearning.learning.model.NoteVM;
import com.backend.elearning.learning.service.NoteService;
import java.util.List;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NoteServiceImpl implements NoteService {

    private final LectureService lectureService;
    private final StudentService studentService;
    private final NoteRepository noteRepository;
    private final EnrollmentLookup enrollmentLookup;

    public NoteServiceImpl(
            LectureService lectureService,
            StudentService studentService,
            NoteRepository noteRepository,
            EnrollmentLookup enrollmentLookup) {
        this.lectureService = lectureService;
        this.studentService = studentService;
        this.noteRepository = noteRepository;
        this.enrollmentLookup = enrollmentLookup;
    }

    @Override
    @Transactional
    public NoteVM create(NotePostVM notePostVM) {
        Lecture lecture = lectureService
                .findEntityById(notePostVM.lectureId())
                .orElseThrow(() -> new ApplicationException(ErrorCode.LECTURE_NOT_FOUND, notePostVM.lectureId()));
        enrollmentLookup.requireEnrolled(lecture.getSection().getCourse().getId());
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        Student student = studentService
                .findEntityByEmail(email)
                .orElseThrow(() -> new ApplicationException(ErrorCode.STUDENT_NOT_FOUND, email));

        Note note = Note.builder()
                .lecture(lecture)
                .student(student)
                .content(notePostVM.content())
                .time(notePostVM.second())
                .build();

        return NoteVM.fromModel(noteRepository.saveAndFlush(note), lecture.getId());
    }

    @Override
    @Transactional
    public NoteVM update(NotePostVM notePostVM) {
        Note note = noteRepository
                .findByIdCustom(notePostVM.id())
                .orElseThrow(() -> new ApplicationException(ErrorCode.NOTE_NOT_FOUND, notePostVM.id()));
        SecurityUtils.requireCurrentUser(note.getStudent().getEmail());
        enrollmentLookup.requireEnrolled(
                note.getLecture().getSection().getCourse().getId());
        note.setContent(notePostVM.content());
        note.setTime(notePostVM.second());
        return NoteVM.fromModel(noteRepository.saveAndFlush(note), null);
    }

    @Override
    @Transactional
    public void delete(Long noteId) {
        noteRepository.findById(noteId).ifPresent(note -> {
            SecurityUtils.requireCurrentUser(note.getStudent().getEmail());
            noteRepository.delete(note);
        });
    }

    @Override
    public List<NoteVM> getBySectionStudent(Long sectionId) {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        List<Note> notes = noteRepository.findBySection(sectionId, email);
        List<NoteVM> noteVMS =
                notes.stream().map(note -> NoteVM.fromModel(note, null)).toList();
        return noteVMS;
    }

    @Override
    public List<NoteVM> getAllByCourse(Long courseId) {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        List<Note> notes = noteRepository.findByCourse(courseId, email);
        List<NoteVM> noteVMS =
                notes.stream().map(note -> NoteVM.fromModel(note, null)).toList();
        return noteVMS;
    }
}
