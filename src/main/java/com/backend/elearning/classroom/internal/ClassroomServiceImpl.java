package com.backend.elearning.classroom.internal;
import com.backend.elearning.classroom.model.Classroom;
import com.backend.elearning.classroom.model.ClassroomGetVM;
import com.backend.elearning.classroom.model.ClassroomPostVM;
import com.backend.elearning.classroom.model.ClassroomVM;
import com.backend.elearning.classroom.service.ClassroomService;
import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;

import com.backend.elearning.common.entity.Event;
import com.backend.elearning.common.entity.EventType;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.service.CourseService;
import com.backend.elearning.classroom.model.Exercise;
import com.backend.elearning.classroom.model.ExerciseGetVM;
import com.backend.elearning.classroom.service.ExerciseFileService;
import com.backend.elearning.classroom.model.ExerciseFileVM;
import com.backend.elearning.classroom.model.Meeting;
import com.backend.elearning.classroom.model.MeetingGetVM;
import com.backend.elearning.classroom.service.ReferenceFileService;
import com.backend.elearning.classroom.model.ReferenceFileVM;
import com.backend.elearning.classroom.model.Reference;
import com.backend.elearning.classroom.model.ReferenceGetVM;
import com.backend.elearning.common.constant.Constants;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static com.backend.elearning.common.util.DateTimeUtils.convertLocalDateTimeToString;

@Service
public class ClassroomServiceImpl implements ClassroomService {
    private final ClassroomRepository classroomRepository;
    private final CourseService courseService;

    private final ReferenceFileService referenceFileService;

    private final ExerciseFileService exerciseFileService;

    public ClassroomServiceImpl(ClassroomRepository classroomRepository, CourseService courseService, ReferenceFileService referenceFileService, ExerciseFileService exerciseFileService) {
        this.classroomRepository = classroomRepository;
        this.courseService = courseService;
        this.referenceFileService = referenceFileService;
        this.exerciseFileService = exerciseFileService;
    }

    @Override
    public ClassroomVM create(ClassroomPostVM classroomPostVM) {
        Course course = courseService.findEntityById(classroomPostVM.courseId()).orElseThrow();
        Classroom classroom = Classroom.builder()
                .name(classroomPostVM.name())
                .description(classroomPostVM.description())
                .image(classroomPostVM.image())
                .course(course)
                .build();
        Classroom savedClassroom = classroomRepository.saveAndFlush(classroom);
        return ClassroomVM.fromModel(savedClassroom);
    }

    @Override
    public ClassroomVM update(ClassroomPostVM classroomPostVM, Long classroomId) {
        Classroom classroom = classroomRepository.findById(classroomId).orElseThrow();
        classroom.setName(classroom.getName());
        classroom.setDescription(classroomPostVM.description());
        classroom.setImage(classroomPostVM.image());


        Classroom updatedClassroom = classroomRepository.save(classroom);
        return ClassroomVM.fromModel(updatedClassroom);
    }

    @Override
    public List<ClassroomVM> getByCourseId(Long courseId) {
        List<Classroom> classrooms = classroomRepository.findByCourseId(courseId);
        return classrooms.stream().map(ClassroomVM::fromModel).toList();
    }

    @Override
    public ClassroomGetVM getById(Long id) {
        Classroom classroom = classroomRepository.findByIdMeetings(id).orElseThrow(() ->
                new ApplicationException(ErrorCode.SECTION_NOT_FOUND, id));
        classroom = classroomRepository.findByIdReferences(classroom).orElseThrow(() ->
                new ApplicationException(ErrorCode.SECTION_NOT_FOUND, id));
        classroom = classroomRepository.findByIdExercises(classroom).orElseThrow(() ->
                new ApplicationException(ErrorCode.SECTION_NOT_FOUND, id));
        List<Event> events = getByClassroom(classroom);
        return ClassroomGetVM.fromModel(classroom, events);
    }

    private List<Event> getByClassroom(Classroom classroom) {
        List<Event> events = new ArrayList<>();

        List<Meeting> meetings = classroom.getMeetings();

        for (Meeting meeting : meetings) {
            MeetingGetVM meetingGetVM = new MeetingGetVM();
            meetingGetVM.setId(meeting.getId());
            meetingGetVM.setCode(meeting.getCode());
            meetingGetVM.setType(EventType.meeting);
            meetingGetVM.setStartTime(convertLocalDateTimeToString(meeting.getStartTime()));
            meetingGetVM.setEndTime(convertLocalDateTimeToString(meeting.getEndTime()));
            meetingGetVM.setCreatedAt(meeting.getCreatedAt());
            events.add(meetingGetVM);
        }


        List<Reference> references = classroom.getReferences();

        for (Reference reference : references) {
            ReferenceGetVM referenceGetVM = new ReferenceGetVM();
            referenceGetVM.setId(reference.getId());
            referenceGetVM.setType(EventType.reference);
            referenceGetVM.setDescription(reference.getDescription());
            List<ReferenceFileVM> files = referenceFileService.getByReferenceId(reference.getId());
            referenceGetVM.setFiles(files);
            events.add(referenceGetVM);
        }

        List<Exercise> exercises = classroom.getExercises();

        for (Exercise exercise : exercises) {
            ExerciseGetVM exerciseGetVM = new ExerciseGetVM();
            exerciseGetVM.setId(exercise.getId());
            exerciseGetVM.setTitle(exercise.getTitle());
            exerciseGetVM.setDescription(exercise.getDescription());
            exerciseGetVM.setDeadline(convertLocalDateTimeToString(exercise.getSubmission_deadline()));
            exerciseGetVM.setType(EventType.exercise);
            List<ExerciseFileVM> files = exerciseFileService.getByExerciseId(exercise.getId());
            exerciseGetVM.setFiles(files);
            events.add(exerciseGetVM);
        }

        events.sort(Comparator.comparing(Event::getCreatedAt).reversed());
        return events;
    }
}
