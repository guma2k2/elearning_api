package com.backend.elearning.course.model;

import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Setter
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Data
public class Curriculum {
    private Long id;
    private String title;

    private float number;

    private ECurriculumType type;

    private Instant updatedAt;

    public Curriculum(Long id, String title, float number, ECurriculumType type) {
        this.id = id;
        this.title = title;
        this.number = number;
        this.type = type;
    }
}
