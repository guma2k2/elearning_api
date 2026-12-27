package com.backend.elearning.discussion.service;

import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.discussion.model.QuestionLectureGetVM;
import com.backend.elearning.discussion.model.QuestionLecturePostVM;
import com.backend.elearning.discussion.model.QuestionLecturePutVM;
import com.backend.elearning.discussion.model.QuestionLectureVM;

public interface QuestionLectureService {

    QuestionLectureVM create(QuestionLecturePostVM questionLecturePostVM);

    QuestionLectureVM update(QuestionLecturePutVM questionLecturePutVM, Long questionLectureId);

    void delete(Long questionLectureId);

    QuestionLectureGetVM getById(Long questionLectureId);

    PageResponse<QuestionLectureGetVM> getByLectureId(Long lectureId, int pageNum, int pageSize);

    PageResponse<QuestionLectureGetVM> getByCourse(Long courseId, int pageNum, int pageSize);

    PageResponse<QuestionLectureGetVM> getBySection(Long sectionId, int pageNum, int pageSize);
}
