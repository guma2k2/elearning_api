package com.backend.elearning.course.model;

import com.backend.elearning.common.entity.AbstractAuditEntity;
import com.backend.elearning.media.model.Video;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.jspecify.annotations.Nullable;

@Entity
@Table(
        name = "lecture",
        indexes = {
            @Index(name = "idx_lecture_section_id", columnList = "section_id"),
            @Index(name = "idx_lecture_video_id", columnList = "video_id")
        })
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

    /** The file of a deleted lecture's video is removed later, which clears this field. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "video_id", foreignKey = @ForeignKey(name = "fk_lecture_video"))
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Video video;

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
        return video != null && duration > 0;
    }

    public @Nullable UUID getVideoId() {
        return video == null ? null : video.getId();
    }
}
