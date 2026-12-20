package com.backend.elearning.classroom.model;

import com.backend.elearning.classroom.model.Classroom;
import com.backend.elearning.common.entity.AbstractAuditEntity;
import com.backend.elearning.classroom.model.ExerciseFile;
import com.backend.elearning.classroom.model.Reference;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "exercise")
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@ToString
@Builder
public class Exercise extends AbstractAuditEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String title;

    private String description;

    private LocalDateTime submission_deadline;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "classroom_id")
    private Classroom classroom;

    @OneToMany(mappedBy = "exercise", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<ExerciseFile> exerciseFiles = new ArrayList<>();

}
