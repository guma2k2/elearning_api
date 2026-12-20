package com.backend.elearning.discussion.model;


import com.backend.elearning.common.entity.AbstractAuditEntity;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.order.model.OrderDetail;
import com.backend.elearning.discussion.model.StudentAnswer;
import com.backend.elearning.discussion.model.UserAnswer;
import com.backend.elearning.course.model.Quiz;
import com.backend.elearning.identity.model.Student;
import jakarta.persistence.*;
import lombok.*;

import java.util.ArrayList;
import java.util.List;


@Entity
@Table(name = "question_lecture")
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Builder
public class QuestionLecture extends AbstractAuditEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String title;


    private String description;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lecture_id")
    private Lecture lecture;


    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id")
    private Student student;

    @OneToMany(mappedBy = "questionLecture", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<UserAnswer> userAnswers = new ArrayList<>();


    @OneToMany(mappedBy = "questionLecture", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<StudentAnswer> studentAnswers = new ArrayList<>();
}
