package com.backend.elearning.course.service;

import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.CourseAssignPromotion;
import com.backend.elearning.course.model.CourseLearningVm;
import com.backend.elearning.course.model.CourseListGetVM;
import com.backend.elearning.course.model.CoursePostVM;
import com.backend.elearning.course.model.CourseStatus;
import com.backend.elearning.course.model.CourseStatusPostVM;
import com.backend.elearning.course.model.CourseVM;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;

public interface CourseService {
    PageResponse<CourseVM> getPageableCourses(int pageNum, int pageSize, String keyword, CourseStatus status);

    CourseVM create(CoursePostVM coursePostVM);

    CourseVM update(CoursePostVM coursePostVM, Long userId, Long courseId);

    /** Outline only, because anyone may call it. */
    CourseVM getCourseById(Long id);

    /** Full content, for the owner of the course and admins. */
    CourseVM getCourseByIdForStaff(Long id);

    CourseListGetVM getCourseListGetVMById(Long id);

    /** Full content without an access check. The caller must have checked access to the course. */
    CourseLearningVm getCourseBySlug(String slug);

    List<CourseListGetVM> getByUserId(Long userId);

    PageResponse<CourseListGetVM> getCoursesByMultiQuery(
            int pageNum,
            int pageSize,
            String title,
            Float rating,
            List<String> level,
            List<Boolean> free,
            String categoryName,
            Integer topicId);

    void delete(Long id);

    void updateStatusCourse(CourseStatusPostVM courseStatusPostVM, Long courseId);

    List<CourseAssignPromotion> getByPromotionId(Long promotionId);

    List<CourseListGetVM> getCoursesByCategory(String categoryName, int pageNum, int pageSize);

    List<String> getSuggestion(String keyword);

    PageResponse<CourseVM> advanceSearchWithSpecifications(Pageable pageable, String[] course, String[] category);

    Optional<Course> findEntityById(Long id);

    Optional<Course> findEntityByIdWithSections(Long id);

    Optional<Course> findEntityBySlugWithSections(String slug);

    List<Course> findEntitiesByUserId(Long userId);

    long findTotalCourses(String email);

    void deleteEntity(Course course);
}
