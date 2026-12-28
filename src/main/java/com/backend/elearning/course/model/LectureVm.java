package com.backend.elearning.course.model;

import com.backend.elearning.common.util.DateTimeUtils;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@AllArgsConstructor
@NoArgsConstructor
@Setter
@Getter
public class LectureVm extends Curriculum {
    private UUID videoId;

    private String lectureDetails;

    private float duration;

    private String formattedDuration;
    private boolean finished;
    private int watchingSecond = 0;

    public LectureVm(Lecture lecture) {
        super(
                lecture.getId(),
                lecture.getTitle(),
                lecture.getNumber(),
                ECurriculumType.lecture,
                lecture.getUpdatedAt() != null
                        ? DateTimeUtils.convertLocalDateTimeToMonthYearText(lecture.getUpdatedAt())
                        : "");
        this.videoId = lecture.getVideoId();
        this.lectureDetails = lecture.getLectureDetails();
        this.duration = lecture.getDuration();
        this.formattedDuration = "";
    }

    public LectureVm(Lecture lecture, boolean finished, int watchingSecond) {
        super(
                lecture.getId(),
                lecture.getTitle(),
                lecture.getNumber(),
                ECurriculumType.lecture,
                lecture.getUpdatedAt() != null
                        ? DateTimeUtils.convertLocalDateTimeToMonthYearText(lecture.getUpdatedAt())
                        : "");
        this.videoId = lecture.getVideoId();
        this.lectureDetails = lecture.getLectureDetails();
        this.duration = lecture.getDuration();
        this.formattedDuration = "";
        this.finished = finished;
        this.watchingSecond = watchingSecond;
    }
}
