package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.CourseStatus;
import com.backend.elearning.course.model.Lecture;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Checks who can write, edit, delete and read lecture questions and their answers. */
class DiscussionAccessTest extends DiscussionApiTest {

    @Test
    void enrolledStudentCanWriteEditAndDelete_whenTheCourseIsNotPublished() throws Exception {
        updateCourse(course -> course.setStatus(CourseStatus.UNPUBLISHED));
        RequestPostProcessor student = as(enrolledStudent, "STUDENT");
        Long question = saveQuestion(enrolledStudent);
        Long answer = saveStudentAnswer(question, enrolledStudent);

        expectStatus("200", send(HttpMethod.POST, QUESTIONS, questionBody(lectureId), student));
        expectStatus("200", send(HttpMethod.PUT, QUESTIONS + "/" + question, questionBody(lectureId), student));
        expectStatus("200", send(HttpMethod.POST, STUDENT_ANSWERS, answerBody(question), student));
        expectStatus("200", send(HttpMethod.PUT, STUDENT_ANSWERS + "/" + answer, answerBody(question), student));
        assertThat(discussion()).containsExactly("Changed", "Changed", "Changed", "Changed");

        expectError(
                send(HttpMethod.DELETE, QUESTIONS + "/" + question, "", student),
                "400",
                ErrorCode.QUESTION_ALREADY_ANSWERED);
        expectStatus("204", send(HttpMethod.DELETE, STUDENT_ANSWERS + "/" + answer, "", student));
        assertThat(discussion()).hasSize(3);
    }

    @Test
    void studentWithoutEnrollmentCanOnlyDelete() throws Exception {
        // This student is enrolled in the first course only, and all changes are to the second one.
        String email = enrolledStudent;
        Long ownLecture = lectureId;
        Long ownQuestion = saveQuestion(email);
        createCourse();
        RequestPostProcessor student = as(email, "STUDENT");
        Long question = saveQuestion(email);
        Long answer = saveStudentAnswer(saveQuestion(enrolledStudent), email);

        for (ResultActions refused : List.of(
                send(HttpMethod.POST, QUESTIONS, questionBody(lectureId), student),
                send(HttpMethod.PUT, QUESTIONS + "/" + question, questionBody(ownLecture), student),
                send(HttpMethod.POST, STUDENT_ANSWERS, answerBody(question), student),
                send(HttpMethod.PUT, STUDENT_ANSWERS + "/" + answer, answerBody(ownQuestion), student))) {
            expectError(refused, "403", ErrorCode.COURSE_NOT_ENROLLED);
        }
        assertThat(discussion()).containsExactly("Before", "Before", "Before");

        expectStatus("204", send(HttpMethod.DELETE, QUESTIONS + "/" + question, "", student));
        expectStatus("204", send(HttpMethod.DELETE, STUDENT_ANSWERS + "/" + answer, "", student));
        assertThat(discussion()).containsExactly("Before");
    }

    @Test
    void onlyTheAuthorCanEdit() throws Exception {
        transaction.executeWithoutResult(_ -> enroll(otherStudent));
        Long question = saveQuestion(enrolledStudent);
        Long studentAnswer = saveStudentAnswer(question, enrolledStudent);
        Long staffAnswer = saveStaffAnswer(question, owner);

        for (RequestPostProcessor other : List.of(as(otherStudent, "STUDENT"), as(owner, "INSTRUCTOR"), admin())) {
            expectUnauthorized(send(HttpMethod.PUT, QUESTIONS + "/" + question, questionBody(lectureId), other));
            expectUnauthorized(
                    send(HttpMethod.PUT, STUDENT_ANSWERS + "/" + studentAnswer, answerBody(question), other));
        }
        for (RequestPostProcessor other :
                List.of(as(otherStudent, "STUDENT"), as(otherInstructor, "INSTRUCTOR"), admin())) {
            expectUnauthorized(send(HttpMethod.PUT, STAFF_ANSWERS + "/" + staffAnswer, answerBody(question), other));
        }

        assertThat(discussion()).containsExactly("Before", "Before", "Before");
    }

    @Test
    void onlyTheAuthorAndAdminsCanDelete() throws Exception {
        transaction.executeWithoutResult(_ -> enroll(otherStudent));
        Long unanswered = saveQuestion(enrolledStudent);
        Long question = saveQuestion(enrolledStudent);
        List<String> paths = List.of(
                QUESTIONS + "/" + unanswered,
                STUDENT_ANSWERS + "/" + saveStudentAnswer(question, enrolledStudent),
                STAFF_ANSWERS + "/" + saveStaffAnswer(question, owner));

        for (String path : paths) {
            expectUnauthorized(send(HttpMethod.DELETE, path, "", as(otherStudent, "STUDENT")));
            expectUnauthorized(send(HttpMethod.DELETE, path, "", as(otherInstructor, "INSTRUCTOR")));
        }
        assertThat(discussion()).hasSize(4);

        for (String path : paths) {
            expectStatus("204", send(HttpMethod.DELETE, path, "", admin()));
        }
        assertThat(discussion()).hasSize(1);
    }

    @Test
    void ownerAndAdminCanAnswerStudents() throws Exception {
        Long question = saveQuestion(enrolledStudent);
        Long answer = saveStaffAnswer(question, owner);
        // An admin needs an account, because it becomes the author of the answer.
        String admin = otherInstructor;

        expectStatus("200", send(HttpMethod.POST, STAFF_ANSWERS, answerBody(question), as(owner, "INSTRUCTOR")));
        expectStatus("200", send(HttpMethod.POST, STAFF_ANSWERS, answerBody(question), as(admin, "ADMIN")));
        expectStatus(
                "200",
                send(HttpMethod.PUT, STAFF_ANSWERS + "/" + answer, answerBody(question), as(owner, "INSTRUCTOR")));

        assertThat(discussion()).containsExactly("Before", "Changed", "Changed", "Changed");
    }

    @Test
    void anotherInstructorCannotAnswerOrEditAnEarlierAnswer() throws Exception {
        Long question = saveQuestion(enrolledStudent);
        Long earlierAnswer = saveStaffAnswer(question, otherInstructor);
        RequestPostProcessor other = as(otherInstructor, "INSTRUCTOR");

        expectUnauthorized(send(HttpMethod.POST, STAFF_ANSWERS, answerBody(question), other));
        expectUnauthorized(send(HttpMethod.PUT, STAFF_ANSWERS + "/" + earlierAnswer, answerBody(question), other));
        assertThat(discussion()).containsExactly("Before", "Before");

        expectStatus("204", send(HttpMethod.DELETE, STAFF_ANSWERS + "/" + earlierAnswer, "", other));
        assertThat(discussion()).containsExactly("Before");
    }

    @Test
    void sharingAnEmailGivesNoAccessToTheOtherAccountType() throws Exception {
        Long unanswered = saveQuestion(enrolledStudent);
        Long question = saveQuestion(enrolledStudent);
        Long studentAnswer = saveStudentAnswer(question, enrolledStudent);
        Long staffAnswer = saveStaffAnswer(question, owner);
        RequestPostProcessor studentAsStaff = as(enrolledStudent, "INSTRUCTOR");
        RequestPostProcessor ownerAsStudent = as(owner, "STUDENT");
        List<String> before = discussion();

        for (ResultActions refused : List.of(
                send(HttpMethod.POST, QUESTIONS, questionBody(lectureId), studentAsStaff),
                send(HttpMethod.PUT, QUESTIONS + "/" + unanswered, questionBody(lectureId), studentAsStaff),
                send(HttpMethod.DELETE, QUESTIONS + "/" + unanswered, "", studentAsStaff),
                send(HttpMethod.POST, STUDENT_ANSWERS, answerBody(question), studentAsStaff),
                send(HttpMethod.PUT, STUDENT_ANSWERS + "/" + studentAnswer, answerBody(question), studentAsStaff),
                send(HttpMethod.DELETE, STUDENT_ANSWERS + "/" + studentAnswer, "", studentAsStaff),
                send(HttpMethod.POST, STAFF_ANSWERS, answerBody(question), ownerAsStudent),
                send(HttpMethod.PUT, STAFF_ANSWERS + "/" + staffAnswer, answerBody(question), ownerAsStudent),
                send(HttpMethod.DELETE, STAFF_ANSWERS + "/" + staffAnswer, "", ownerAsStudent))) {
            expectUnauthorized(refused);
        }
        for (String list : lists()) {
            expectError(read(list, ownerAsStudent), "403", ErrorCode.COURSE_NOT_ENROLLED);
        }

        assertThat(discussion()).isEqualTo(before);
    }

    @Test
    void peopleWithAccessCanReadTheDiscussion() throws Exception {
        Long question = saveQuestion(enrolledStudent);
        saveStudentAnswer(question, enrolledStudent);
        saveStaffAnswer(question, owner);

        for (String list : lists()) {
            for (RequestPostProcessor caller :
                    List.of(as(enrolledStudent, "STUDENT"), as(owner, "INSTRUCTOR"), admin())) {
                read(list, caller)
                        .andExpect(jsonPath("$.status").value("200"))
                        .andExpect(jsonPath("$.data.content.length()").value(1))
                        .andExpect(jsonPath("$.data.content[0].title").value("Before"))
                        .andExpect(
                                jsonPath("$.data.content[0].answers.length()").value(2));
            }
        }
    }

    @Test
    void oneQuestionHasTheAccessOfTheLists() throws Exception {
        Long question = saveQuestion(enrolledStudent);
        saveStudentAnswer(question, enrolledStudent);
        saveStaffAnswer(question, owner);
        String path = QUESTIONS + "/" + question;

        for (RequestPostProcessor caller : List.of(as(enrolledStudent, "STUDENT"), as(owner, "INSTRUCTOR"), admin())) {
            read(path, caller)
                    .andExpect(jsonPath("$.status").value("200"))
                    .andExpect(jsonPath("$.data.id").value(question.intValue()))
                    .andExpect(jsonPath("$.data.answers.length()").value(2));
        }

        expectError(read(path, as(otherStudent, "STUDENT")), "403", ErrorCode.COURSE_NOT_ENROLLED);
        expectUnauthorized(read(path, as(otherInstructor, "INSTRUCTOR")));
        expectError(read(path, anonymous()), "401", ErrorCode.UNAUTHENTICATED);
        expectError(read(QUESTIONS + "/" + UNKNOWN_ID, admin()), "400", ErrorCode.QUESTION_LECTURE_NOT_FOUND);

        transaction.executeWithoutResult(
                _ -> entityManager.find(Lecture.class, lectureId).setDeletedAt(LocalDateTime.now()));
        for (RequestPostProcessor caller : List.of(as(enrolledStudent, "STUDENT"), as(owner, "INSTRUCTOR"), admin())) {
            expectError(read(path, caller), "400", ErrorCode.QUESTION_LECTURE_NOT_FOUND);
        }
    }

    @Test
    void othersCannotReadTheDiscussion() throws Exception {
        saveQuestion(enrolledStudent);
        String studentOfFirstCourse = enrolledStudent;
        createCourse();
        saveQuestion(enrolledStudent);

        for (String list : lists()) {
            expectError(read(list, as(otherStudent, "STUDENT")), "403", ErrorCode.COURSE_NOT_ENROLLED);
            expectError(read(list, as(studentOfFirstCourse, "STUDENT")), "403", ErrorCode.COURSE_NOT_ENROLLED);
            expectUnauthorized(read(list, as(otherInstructor, "INSTRUCTOR")));
            expectError(read(list, anonymous()), "401", ErrorCode.UNAUTHENTICATED);
        }
    }

    @Test
    void questionsAndAnswersAreAcceptedOnceTheEnrollmentIsSaved() throws Exception {
        Long question = saveQuestion(enrolledStudent);
        RequestPostProcessor student = as(otherStudent, "STUDENT");

        expectError(
                sendDuringEnrollment(
                        otherStudent, () -> send(HttpMethod.POST, STUDENT_ANSWERS, answerBody(question), student)),
                "403",
                ErrorCode.COURSE_NOT_ENROLLED);
        assertThat(discussion()).containsExactly("Before");

        expectStatus("200", send(HttpMethod.POST, STUDENT_ANSWERS, answerBody(question), student));
        expectStatus("200", send(HttpMethod.POST, QUESTIONS, questionBody(lectureId), student));
    }

    @Test
    void unknownIdsAndAnonymousCallersAreRefused() throws Exception {
        RequestPostProcessor student = as(enrolledStudent, "STUDENT");
        String unknown = "/" + UNKNOWN_ID;

        expectError(
                send(HttpMethod.POST, QUESTIONS, questionBody(UNKNOWN_ID), student),
                "400",
                ErrorCode.LECTURE_NOT_FOUND);
        expectError(
                send(HttpMethod.PUT, QUESTIONS + unknown, questionBody(lectureId), student),
                "400",
                ErrorCode.QUESTION_LECTURE_NOT_FOUND);
        expectError(
                send(HttpMethod.DELETE, QUESTIONS + unknown, "", student), "400", ErrorCode.QUESTION_LECTURE_NOT_FOUND);
        for (String answers : List.of(STUDENT_ANSWERS, STAFF_ANSWERS)) {
            RequestPostProcessor caller = answers.equals(STUDENT_ANSWERS) ? student : admin();
            expectError(
                    send(HttpMethod.POST, answers, answerBody(UNKNOWN_ID), caller),
                    "400",
                    ErrorCode.QUESTION_LECTURE_NOT_FOUND);
            expectError(
                    send(HttpMethod.PUT, answers + unknown, answerBody(UNKNOWN_ID), caller),
                    "400",
                    ErrorCode.ANSWER_NOT_FOUND);
            expectStatus("204", send(HttpMethod.DELETE, answers + unknown, "", caller));
        }

        for (String path : List.of(QUESTIONS, STUDENT_ANSWERS, STAFF_ANSWERS)) {
            expectError(send(HttpMethod.POST, path, "{}", anonymous()), "401", ErrorCode.UNAUTHENTICATED);
            expectError(send(HttpMethod.PUT, path + unknown, "{}", anonymous()), "401", ErrorCode.UNAUTHENTICATED);
            expectError(send(HttpMethod.DELETE, path + unknown, "", anonymous()), "401", ErrorCode.UNAUTHENTICATED);
        }
    }
}
