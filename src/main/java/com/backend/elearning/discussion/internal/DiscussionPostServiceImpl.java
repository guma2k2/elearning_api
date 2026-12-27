package com.backend.elearning.discussion.internal;

import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.discussion.api.DiscussionPost;
import com.backend.elearning.discussion.model.QuestionLecture;
import com.backend.elearning.discussion.model.QuestionLectureRepo;
import com.backend.elearning.discussion.model.StudentAnswerRepo;
import com.backend.elearning.discussion.model.UserAnswerRepo;
import com.backend.elearning.discussion.service.DiscussionPostService;
import com.backend.elearning.identity.model.AccountRef;
import com.backend.elearning.identity.model.AccountType;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.User;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class DiscussionPostServiceImpl implements DiscussionPostService {

    QuestionLectureRepo questionLectureRepo;
    StudentAnswerRepo studentAnswerRepo;
    UserAnswerRepo userAnswerRepo;

    @Override
    @Transactional(readOnly = true)
    public Optional<DiscussionPost> findQuestion(Long questionId) {
        return questionLectureRepo
                .findById(questionId)
                .map(question -> byStudent(question, question.getStudent(), question.getDescription()));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<DiscussionPost> findAnswer(AccountType authorType, Long answerId) {
        return switch (authorType) {
            case STUDENT ->
                studentAnswerRepo
                        .findById(answerId)
                        .map(answer ->
                                byStudent(answer.getQuestionLecture(), answer.getStudent(), answer.getContent()));
            case STAFF ->
                userAnswerRepo
                        .findById(answerId)
                        .map(answer -> byStaff(answer.getQuestionLecture(), answer.getUser(), answer.getContent()));
        };
    }

    private static DiscussionPost byStudent(QuestionLecture question, Student author, @Nullable String text) {
        return post(question, author.ref(), fullName(author.getFirstName(), author.getLastName()), text);
    }

    private static DiscussionPost byStaff(QuestionLecture question, User author, @Nullable String text) {
        return post(question, author.ref(), fullName(author.getFirstName(), author.getLastName()), text);
    }

    private static DiscussionPost post(
            QuestionLecture question, AccountRef author, @Nullable String authorName, @Nullable String text) {
        Lecture lecture = question.getLecture();
        Course course = lecture.getSection().getCourse();
        return new DiscussionPost(
                course.getId(),
                course.getTitle(),
                course.getSlug(),
                course.getUser() == null ? null : course.getUser().getId(),
                lecture.getId(),
                lecture.getTitle(),
                question.getId(),
                question.getTitle(),
                question.getStudent().getId(),
                author,
                authorName,
                text);
    }

    /** Students can leave out their name. */
    private static @Nullable String fullName(@Nullable String firstName, @Nullable String lastName) {
        String name = Stream.of(firstName, lastName).filter(Objects::nonNull).collect(Collectors.joining(" "));
        return name.isBlank() ? null : name;
    }
}
