package com.backend.elearning.course.model;

import com.backend.elearning.common.entity.AbstractAuditEntity;
import com.backend.elearning.common.entity.CustomAuditingEntityListener;
import com.backend.elearning.course.model.Section;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "lecture")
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

    private String lectureDetails;

    private int duration;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "section_id")
    private Section section;

    public Lecture(LecturePostVM lecturePostVM, Section section) {
        this.title = lecturePostVM.title();
        this.number = lecturePostVM.number();
        this.videoId = lecturePostVM.video();
        this.lectureDetails = lecturePostVM.lectureDetails();
        this.duration = lecturePostVM.duration();
        this.section = section;
    }
}
