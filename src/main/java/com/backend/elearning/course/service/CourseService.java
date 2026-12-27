package com.backend.elearning.course.service;

import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.CourseLearningVm;
import com.backend.elearning.course.model.CourseListGetVM;
import com.backend.elearning.course.model.CoursePostVM;
import com.backend.elearning.course.model.CourseStatus;
import com.backend.elearning.course.model.CourseStatusPostVM;
import com.backend.elearning.course.model.CourseVM;
import com.backend.elearning.course.model.ELevel;
import com.backend.elearning.course.model.RequiredItems;
import com.backend.elearning.course.model.StaffCourseVM;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public interface CourseService {
    PageResponse<StaffCourseVM> getPageableCourses(
            int pageNum, int pageSize, String keyword, CourseStatus status, boolean editedSinceReview);

    StaffCourseVM create(CoursePostVM coursePostVM);

    StaffCourseVM update(CoursePostVM coursePostVM, Long courseId);

    /** Outline of a course on sale only, because anyone may call it. */
    CourseVM getCourseById(Long id);

    /** Full content, for the owner of the course and admins. */
    StaffCourseVM getCourseByIdForStaff(Long id);

    CourseListGetVM getCourseListGetVMById(Long id);

    /** The same as {@link #getCourseListGetVMById} for many courses, by course id. */
    Map<Long, CourseListGetVM> getCourseListGetVMsByIds(Collection<Long> ids);

    /** Full content without an access check. The caller must have checked access to the course. */
    CourseLearningVm getCourseBySlug(String slug);

    /** What a student has to finish in the course. */
    RequiredItems getRequiredItems(Long courseId);

    List<CourseListGetVM> getByUserId(Long userId);

    PageResponse<CourseListGetVM> getCoursesByMultiQuery(
            int pageNum,
            int pageSize,
            String title,
            Double rating,
            List<ELevel> level,
            List<Boolean> free,
            String categoryName);

    void delete(Long id);

    void updateStatusCourse(CourseStatusPostVM courseStatusPostVM, Long courseId);

    void submit(Long courseId);

    /** Cancels a submission or stops selling the course. */
    void unpublish(Long courseId);

    /** Call this after the prices in the cached lists have changed. */
    void clearCachedLists();

    List<CourseListGetVM> getCoursesByCategory(String categoryName, int pageNum, int pageSize);

    List<String> getSuggestion(String keyword);

    /** Refuses a course that is not published, with the same error as for an unknown id. */
    Course getCourseOnSale(Long id);

    /** Returns the given courses that are published. */
    Set<Long> findCourseIdsOnSale(Collection<Long> ids);

    Optional<Course> findEntityById(Long id);

    Optional<Course> findEntityByIdWithSections(Long id);

    Optional<Course> findEntityBySlugWithSections(String slug);

    List<Course> findEntitiesByUserId(Long userId);

    long findTotalCourses(String email);

    void deleteEntity(Course course);
}
