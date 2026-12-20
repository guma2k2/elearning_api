package com.backend.elearning.classroom.model;

import com.backend.elearning.common.entity.AbstractAuditEntity;
import com.backend.elearning.classroom.model.Exercise;
import com.backend.elearning.classroom.model.Reference;
import com.backend.elearning.identity.model.Student;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "exercise_file")
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@ToString
@Builder
public class ExerciseFile {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String fileName;

    private String fileUrl;


    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "exercise_id")
    private Exercise exercise;


}
