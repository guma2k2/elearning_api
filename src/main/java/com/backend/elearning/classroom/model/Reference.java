package com.backend.elearning.classroom.model;

import com.backend.elearning.classroom.model.Classroom;
import com.backend.elearning.common.entity.AbstractAuditEntity;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.classroom.model.ExerciseFile;
import com.backend.elearning.classroom.model.ReferenceFile;
import jakarta.persistence.*;
import lombok.*;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "reference")
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@ToString
@Builder
public class Reference extends AbstractAuditEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String description;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "classroom_id")
    private Classroom classroom;

    @OneToMany(mappedBy = "reference", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<ReferenceFile> referenceFiles = new ArrayList<>();

}
