package com.backend.elearning.course.model;

import com.backend.elearning.course.model.Category;
import com.backend.elearning.common.entity.AbstractAuditEntity;
import com.backend.elearning.course.model.Section;
import com.backend.elearning.course.model.Topic;
import com.backend.elearning.identity.model.User;
import jakarta.persistence.*;
import lombok.*;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Entity
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Builder
@Table(name = "course", indexes = {
        @Index(name = "idx_course_title", columnList = "title")
})
public class Course extends AbstractAuditEntity {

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

    @ManyToOne
    @JoinColumn(name = "user_id")
    private User user;

    @ManyToOne
    @JoinColumn(name = "topic_id")
    private Topic topic;

    @ManyToOne
    @JoinColumn(name = "category_id")
    private Category category;

    @OneToMany(mappedBy = "course", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<Section> sections = new ArrayList<>();
}
