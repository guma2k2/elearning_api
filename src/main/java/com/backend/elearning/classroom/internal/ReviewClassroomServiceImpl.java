package com.backend.elearning.classroom.internal;
import com.backend.elearning.classroom.model.ReviewClassroom;
import com.backend.elearning.classroom.model.ReviewClassroomPostVM;
import com.backend.elearning.classroom.model.ReviewClassroomRepo;
import com.backend.elearning.classroom.model.ReviewClassroomVM;
import com.backend.elearning.classroom.service.ReviewClassroomService;
import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;

import com.backend.elearning.classroom.model.Classroom;
import com.backend.elearning.classroom.internal.ClassroomRepository;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.service.StudentService;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;


@Service
public class ReviewClassroomServiceImpl implements ReviewClassroomService{

    private final ReviewClassroomRepo reviewClassroomRepo;

    private final StudentService studentService;

    private final ClassroomRepository classroomRepository;

    public ReviewClassroomServiceImpl(ReviewClassroomRepo reviewClassroomRepo, StudentService studentService, ClassroomRepository classroomRepository) {
        this.reviewClassroomRepo = reviewClassroomRepo;
        this.studentService = studentService;
        this.classroomRepository = classroomRepository;
    }

    @Override
    public ReviewClassroomVM create(ReviewClassroomPostVM reviewPost) {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        Student student = studentService.findEntityByEmail(email).orElseThrow();
        Classroom classroom = classroomRepository.findById(reviewPost.classroomId()).orElseThrow();
        ReviewClassroom review = ReviewClassroom
                .builder()
                .student(student)
                .classroom(classroom)
                .content(reviewPost.content())
                .ratingStar(reviewPost.ratingStar())
                .build();
        ReviewClassroom savedReview = reviewClassroomRepo.save(review);
        return ReviewClassroomVM.fromModel(savedReview);
    }

    @Override
    public ReviewClassroomVM updateReview(ReviewClassroomPostVM reviewPost, Long reviewId) {
        ReviewClassroom review = reviewClassroomRepo.findById(reviewId).orElseThrow();
        review.setRatingStar(reviewPost.ratingStar());
        review.setContent(reviewPost.content());
        review.setUpdatedAt(LocalDateTime.now());
        ReviewClassroom updatedReview = reviewClassroomRepo.save(review);
        return ReviewClassroomVM.fromModel(updatedReview);
    }

    @Override
    public List<ReviewClassroomVM> findByClassroomId(Long classroomId) {

        List<ReviewClassroom> reviewClassrooms = reviewClassroomRepo.findByClassroom(classroomId);

        return reviewClassrooms.stream().map(reviewClassroom -> ReviewClassroomVM.fromModel(reviewClassroom)).toList();
    }

    @Override
    public ReviewClassroomVM getByStudent() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        ReviewClassroom review = reviewClassroomRepo.findByStudent(email).orElseThrow(() -> new ApplicationException(ErrorCode.BAD_REQUEST));
        return ReviewClassroomVM.fromModel(review);
    }
}
