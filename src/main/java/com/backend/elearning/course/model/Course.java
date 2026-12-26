package com.backend.elearning.course.model;

import com.backend.elearning.common.entity.AbstractAuditEntity;
import com.backend.elearning.identity.model.User;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Builder
@Table(
        name = "course",
        indexes = {@Index(name = "idx_course_title", columnList = "title")},
        uniqueConstraints = {@UniqueConstraint(name = "uk_course_slug", columnNames = "slug")})
public class Course extends AbstractAuditEntity {

    private static final long MIN_PRICE = 1;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 60)
    private String title;

    private String slug;

    private String headline;

    private String[] objectives;

    private String[] requirements;

    private String[] targetAudiences;

    @Column(columnDefinition = "TEXT")
    private String description;

    private String imageId;

    @Enumerated(EnumType.STRING)
    private ELevel level;

    private boolean free;

    @Enumerated(EnumType.STRING)
    private CourseStatus status;

    private String reasonRefused;

    private Long price;

    /** Last change to the course or its sections, lectures, quizzes and questions. */
    private LocalDateTime contentUpdatedAt;

    /** Last time an admin approved or rechecked the course. */
    private LocalDateTime reviewedAt;

    @ManyToOne
    @JoinColumn(name = "user_id")
    private User user;

    @ManyToOne
    @JoinColumn(name = "category_id")
    private Category category;

    @OneToMany(mappedBy = "course", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<Section> sections = new ArrayList<>();

    public List<Section> getVisibleSections() {
        return sections.stream()
                .filter(section -> section.getDeletedAt() == null)
                .toList();
    }

    public static boolean isPriceValid(boolean free, Long price) {
        return free || (price != null && price >= MIN_PRICE);
    }
}
