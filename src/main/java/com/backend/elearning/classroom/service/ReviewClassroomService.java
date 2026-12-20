package com.backend.elearning.classroom.service;
import com.backend.elearning.classroom.model.ReviewClassroomPostVM;
import com.backend.elearning.classroom.model.ReviewClassroomVM;



import java.util.List;

public interface ReviewClassroomService {

    ReviewClassroomVM create(ReviewClassroomPostVM reviewPost);
    ReviewClassroomVM updateReview(ReviewClassroomPostVM reviewPost, Long reviewId);
    List<ReviewClassroomVM> findByClassroomId(Long classroomId);

    ReviewClassroomVM getByStudent();
}
