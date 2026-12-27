package com.backend.elearning.course.model;

import com.backend.elearning.common.entity.AbstractAuditEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

@Entity
@Table(
        name = "lecture",
        indexes = {@Index(name = "idx_lecture_section_id", columnList = "section_id")})
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Builder
@ToString
public class Lecture extends AbstractAuditEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 80)
    private String title;

    private float number;

    private String videoId;

    @Column(columnDefinition = "TEXT")
    private String lectureDetails;

    private int duration;

    /** Set when the content was deleted. Students' data still refers to it, so the row stays. */
    private LocalDateTime deletedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "section_id")
    private Section section;

    /** Only then can the watched time decide whether a student finished it. */
    public boolean hasTimedVideo() {
        return videoId != null && !videoId.isBlank() && duration > 0;
    }

    public Lecture(LecturePostVM lecturePostVM, Section section) {
        this.title = lecturePostVM.title();
        this.number = lecturePostVM.number();
        this.videoId = lecturePostVM.video();
        this.lectureDetails = lecturePostVM.lectureDetails();
        this.duration = lecturePostVM.duration();
        this.section = section;
    }
}
