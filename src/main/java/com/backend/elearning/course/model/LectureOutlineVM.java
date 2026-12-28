package com.backend.elearning.course.model;

import lombok.Getter;

/** What anyone may see of a lecture. Never add the video or the lecture text here. */
@Getter
public class LectureOutlineVM extends Curriculum {

    private final float duration;
    private final String formattedDuration;

    public LectureOutlineVM(Lecture lecture, String formattedDuration) {
        super(
                lecture.getId(),
                lecture.getTitle(),
                lecture.getNumber(),
                ECurriculumType.lecture,
                lecture.getUpdatedAt());
        this.duration = lecture.getDuration();
        this.formattedDuration = formattedDuration;
    }
}
