package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.CourseStatus;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.discussion.model.QuestionLecture;
import com.backend.elearning.discussion.model.StudentAnswer;
import com.backend.elearning.discussion.model.UserAnswer;
import com.backend.elearning.learning.model.Note;
import com.backend.elearning.media.internal.UnusedMediaRemoval;
import com.backend.elearning.media.model.EMediaType;
import com.backend.elearning.review.internal.ReviewMediaUsage;
import com.backend.elearning.review.model.ReviewStatus;
import jakarta.persistence.metamodel.Attribute;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;

/** Deleting unused images and files (spec 019, parts C and D). */
class UnusedMediaRemovalTest extends MediaApiTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2027, 1, 10, 12, 0);

    /** Every field in which the job looks for links. */
    private static final List<String> SEARCHED = List.of(
            "Student.photo",
            "User.photo",
            "User.headline",
            "Category.name",
            "Category.description",
            "Course.imageId",
            "Course.title",
            "Course.headline",
            "Course.objectives",
            "Course.requirements",
            "Course.targetAudiences",
            "Course.description",
            "Course.reasonRefused",
            "Section.title",
            "Section.objective",
            "Lecture.title",
            "Lecture.lectureDetails",
            "Quiz.title",
            "Quiz.description",
            "Question.title",
            "Answer.answerText",
            "Answer.reason",
            "QuestionLecture.title",
            "QuestionLecture.description",
            "StudentAnswer.content",
            "UserAnswer.content",
            "Note.content",
            "Review.content",
            "Review.reasonRefused");

    /** Fields in which nobody puts the link of an image or file. */
    private static final List<String> NOT_SEARCHED = List.of(
            "Setting.value",
            "Course.slug",
            "LoginSession.userAgent",
            "LoginSession.ipAddress",
            "Student.email",
            "Student.password",
            "Student.firstName",
            "Student.lastName",
            "Student.timezone",
            "User.email",
            "User.password",
            "User.firstName",
            "User.lastName",
            "User.timezone",
            "TotpSettings.secretEncrypted",
            "Certificate.code",
            "Certificate.studentName",
            "Certificate.courseTitle",
            "Certificate.instructorName",
            "Certificate.revokedReason",
            "StoredMedia.fileName",
            "StoredMedia.contentType",
            "Notification.eventKey",
            "Notification.data",
            "Coupon.code",
            "Order.reasonFailed",
            "Payout.reference",
            "Payout.bankName",
            "Payout.accountNumber",
            "Payout.accountName",
            "PayoutAccount.bankName",
            "PayoutAccount.accountNumber",
            "PayoutAccount.accountName",
            "Promotion.name",
            "Payment.bankCode",
            "Payment.bankTranNo",
            "Payment.cardType",
            "Payment.paymentCode",
            "Payment.txnRef",
            "PaymentTransaction.providerTransactionId",
            "PaymentTransaction.content",
            "PaymentTransaction.referenceCode");

    @Autowired
    private UnusedMediaRemoval removal;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoSpyBean
    private ReviewMediaUsage reviewMediaUsage;

    @BeforeEach
    void setUp() {
        setTime(NOW);
        updateCourse(course -> course.setStatus(CourseStatus.UNPUBLISHED));
    }

    @Test
    void anImageIsDeletedOnceItWasUnusedForADay() {
        UUID unused = saveImage();
        UUID file = saveMedia(EMediaType.FILE, "application/pdf", 1000);

        runAt(NOW);
        runAt(NOW.plusDays(1).minusSeconds(1));
        expectKept(unused);

        runAt(NOW.plusDays(1));
        expectDeleted(unused);
        expectDeleted(file);
    }

    /** Fails for a new text field. Add it to the MediaUsage of its module, or say here that it never has a link. */
    @Test
    void everyTextFieldIsKnown() {
        List<String> fields = entityManager.getMetamodel().getManagedTypes().stream()
                .filter(type -> type.getJavaType().getName().startsWith("com.backend.elearning"))
                .flatMap(type -> type.getDeclaredAttributes().stream())
                .filter(attribute -> attribute.getJavaType() == String.class
                        || attribute.getJavaType() == String[].class
                        || attribute.isCollection())
                .filter(attribute -> !attribute.isAssociation())
                .map(UnusedMediaRemovalTest::nameOf)
                .toList();

        assertThat(fields)
                .containsExactlyInAnyOrderElementsOf(
                        Stream.concat(SEARCHED.stream(), NOT_SEARCHED.stream()).toList());
    }

    private static String nameOf(Attribute<?, ?> attribute) {
        return attribute.getDeclaringType().getJavaType().getSimpleName() + "." + attribute.getName();
    }

    @Test
    void anImageIsKeptWhileAnyFieldHasIt() {
        Map<String, Long> rows = saveARowOfEachEntity();
        Map<String, UUID> images = new HashMap<>();
        for (String field : SEARCHED) {
            UUID image = saveImage();
            images.put(field, image);
            write(field, rows, image.toString());
        }

        runAt(NOW);
        runAt(NOW.plusDays(2));
        images.forEach((field, image) -> assertThat(media(image)).as(field).isNotNull());

        for (String field : SEARCHED) {
            write(field, rows, "gone " + UUID.randomUUID().toString().substring(0, 8));
        }
        runAt(NOW.plusDays(2));
        images.forEach((field, image) -> assertThat(media(image)).as(field).isNotNull());
        runAt(NOW.plusDays(3));
        images.forEach((field, image) -> assertThat(media(image)).as(field).isNull());
    }

    @Test
    void everyFormOfALinkCounts() {
        UUID direct = saveImage();
        UUID inHtml = saveImage();
        UUID download = saveMedia(EMediaType.FILE, "application/pdf", 1000);
        UUID upperCase = saveImage();
        UUID otherWebsite = saveImage();
        setLectureDetails("See %s, <img src=\"%s\"> and /api/v1/medias/download?fileUrl=%s&fileName=a.pdf or %s"
                .formatted(
                        linkOf(direct),
                        linkOf(inHtml),
                        URLEncoder.encode(linkOf(download), StandardCharsets.UTF_8),
                        linkOf(upperCase).toUpperCase()));
        jdbcTemplate.update(
                "update student set photo = 'https://lh3.googleusercontent.com/a/photo' where email = ?",
                enrolledStudent);

        runAt(NOW);
        runAt(NOW.plusDays(1));

        for (UUID used : List.of(direct, inHtml, download, upperCase)) {
            expectKept(used);
        }
        expectDeleted(otherWebsite);
    }

    @Test
    void deletedContentDoesNotCountButHiddenContentDoes() {
        UUID ofLecture = saveImage();
        UUID ofSection = saveImage();
        UUID ofQuiz = saveImage();
        UUID ofAnswer = saveImage();
        setLectureDetails(linkOf(ofLecture));
        jdbcTemplate.update("update section set objective = ? where id = ?", linkOf(ofSection), sectionId);
        jdbcTemplate.update("update quiz set description = ? where id = ?", linkOf(ofQuiz), quizId);
        jdbcTemplate.update("update answer set reason = ? where question_id = ?", linkOf(ofAnswer), questionId);
        for (String table : List.of("lecture", "section", "quiz")) {
            jdbcTemplate.update(
                    "update " + table + " set deleted_at = now() where id = ?",
                    switch (table) {
                        case "lecture" -> lectureId;
                        case "section" -> sectionId;
                        default -> quizId;
                    });
        }
        UUID ofCourse = saveImage();
        UUID ofReview = saveImage();
        UUID ofAccount = saveImage();
        jdbcTemplate.update("update course set image_id = ? where id = ?", linkOf(ofCourse), courseId);
        Long review = saveReview(enrolledStudent, courseId, 5, ReviewStatus.UNPUBLISHED);
        jdbcTemplate.update("update review set content = ? where id = ?", linkOf(ofReview), review);
        jdbcTemplate.update(
                "update student set photo = ?, active = false where email = ?", linkOf(ofAccount), otherStudent);

        runAt(NOW);
        runAt(NOW.plusDays(1));

        for (UUID deleted : List.of(ofLecture, ofSection, ofQuiz, ofAnswer)) {
            expectDeleted(deleted);
        }
        for (UUID hidden : List.of(ofCourse, ofReview, ofAccount)) {
            expectKept(hidden);
        }
    }

    @Test
    void anImageInTwoPlacesIsKeptUntilBothAreGone() {
        UUID image = saveImage();
        setLectureDetails(linkOf(image));
        jdbcTemplate.update("update course set image_id = ? where id = ?", linkOf(image), courseId);

        setLectureDetails("");
        runAt(NOW);
        runAt(NOW.plusDays(1));
        expectKept(image);

        updateCourse(course -> course.setImageId(null));
        runAt(NOW.plusDays(1));
        runAt(NOW.plusDays(2));
        expectDeleted(image);
    }

    @Test
    void usingAnImageAgainStartsTheCountFromZero() {
        UUID image = saveImage();
        runAt(NOW);
        setLectureDetails(linkOf(image));
        runAt(NOW.plusHours(1));
        setLectureDetails("");

        runAt(NOW.plusHours(25));
        expectKept(image);
        runAt(NOW.plusHours(48));
        expectKept(image);
        runAt(NOW.plusHours(49));
        expectDeleted(image);
    }

    @Test
    void anOldFileIsNeverRemoved() {
        UUID linked = UUID.randomUUID();
        setLectureDetails(linkOf(linked));
        runAt(NOW);
        setLectureDetails("");

        runAt(NOW.plusDays(1));
        runAt(NOW.plusDays(3));

        verify(s3Client, never()).deleteObject(fileOf(linked));
    }

    @Test
    void aVideoIdInATextDoesNotCount() {
        UUID video = saveVideo(owner);
        setLectureDetails(video.toString());

        runAt(NOW);
        runAt(NOW.plusDays(1));

        assertThat(media(video)).isNull();
    }

    @Test
    void anImageUsedDuringTheRunIsKept() {
        UUID image = saveImage();
        runAt(NOW);
        // The job has already read the other modules when it asks the reviews for the first time.
        doAnswer(invocation -> {
                    Object ids = invocation.callRealMethod();
                    setLectureDetails(linkOf(image));
                    return ids;
                })
                .doCallRealMethod()
                .when(reviewMediaUsage)
                .findUsedIds();

        runAt(NOW.plusDays(1));

        expectKept(image);
    }

    @Test
    void nothingIsDeletedWhenAModuleFails() {
        UUID image = saveImage();
        UUID video = saveVideo(owner);
        runAt(NOW);
        doThrow(new IllegalStateException("Test")).when(reviewMediaUsage).findUsedIds();

        assertThatThrownBy(() -> runAt(NOW.plusDays(1))).isInstanceOf(IllegalStateException.class);

        expectKept(image);
        assertThat(media(video)).isNotNull();
        verify(s3Client, never()).deleteObject(any(DeleteObjectRequest.class));
    }

    @Test
    void anS3FailureIsTriedAgainAndStillCounts() {
        UUID failing = saveImage();
        UUID other = saveImage();
        doThrow(S3Exception.builder().statusCode(500).build()).when(s3Client).deleteObject(fileOf(failing));
        runAt(NOW);

        runAt(NOW.plusDays(1));
        expectDeleted(other);
        assertThat(media(failing).getDeletedAt()).isNotNull();

        // The file may be gone already, so using it again does not stop the deletion.
        setLectureDetails(linkOf(failing));
        doReturn(DeleteObjectResponse.builder().build()).when(s3Client).deleteObject(fileOf(failing));
        runAt(NOW.plusDays(1).plusHours(1));
        assertThat(media(failing)).isNull();
    }

    @Test
    void anAdminDeletesImagesButNotVideos() throws Exception {
        UUID image = saveImage();
        UUID oldFile = UUID.randomUUID();
        for (UUID id : List.of(image, oldFile)) {
            deleteMedia(id).andExpect(jsonPath("$.status").value("204"));
            expectDeleted(id);
        }

        deleteMedia(videoId).andExpect(jsonPath("$.status").value("204"));
        assertThat(media(videoId)).isNotNull();
        verify(s3Client, never())
                .deleteObject(argThat((DeleteObjectRequest request) ->
                        request != null && request.key().equals("videos/" + videoId)));

        UUID failing = saveImage();
        doThrow(S3Exception.builder().statusCode(500).build()).when(s3Client).deleteObject(fileOf(failing));
        expectError(deleteMedia(failing), "400", ErrorCode.MEDIA_UPLOAD_FAILED);
        assertThat(media(failing)).isNotNull();
    }

    private Map<String, Long> saveARowOfEachEntity() {
        Map<String, Long> rows = new HashMap<>();
        rows.put("Review", saveReview(enrolledStudent, courseId, 5, ReviewStatus.PUBLISHED));
        transaction.executeWithoutResult(_ -> {
            Lecture lecture = lecture();
            QuestionLecture question = QuestionLecture.builder()
                    .title("Title")
                    .description("Text")
                    .lecture(lecture)
                    .student(findStudent(enrolledStudent))
                    .build();
            entityManager.persist(question);
            StudentAnswer studentAnswer = StudentAnswer.builder()
                    .content("Text")
                    .questionLecture(question)
                    .student(findStudent(enrolledStudent))
                    .build();
            entityManager.persist(studentAnswer);
            UserAnswer userAnswer = UserAnswer.builder()
                    .content("Text")
                    .questionLecture(question)
                    .user(findStaff(owner))
                    .build();
            entityManager.persist(userAnswer);
            Note note = Note.builder()
                    .content("Text")
                    .lecture(lecture)
                    .student(findStudent(enrolledStudent))
                    .build();
            entityManager.persist(note);
            rows.put("QuestionLecture", question.getId());
            rows.put("StudentAnswer", studentAnswer.getId());
            rows.put("UserAnswer", userAnswer.getId());
            rows.put("Note", note.getId());
        });
        rows.put("Student", findStudent(enrolledStudent).getId());
        rows.put("User", findStaff(owner).getId());
        rows.put("Course", courseId);
        rows.put("Section", sectionId);
        rows.put("Lecture", lectureId);
        rows.put("Quiz", quizId);
        rows.put("Question", questionId);
        rows.put(
                "Answer",
                jdbcTemplate.queryForObject("select id from answer where question_id = ?", Long.class, questionId));
        rows.put(
                "Category",
                jdbcTemplate.queryForObject("select category_id from course where id = ?", Long.class, courseId));
        return rows;
    }

    /** The field is written like {@code Course.imageId}. */
    private void write(String field, Map<String, Long> rows, String value) {
        String entity = field.substring(0, field.indexOf('.'));
        String table = entity.equals("User") ? "\"user\"" : toSnakeCase(entity);
        String column = toSnakeCase(field.substring(field.indexOf('.') + 1));
        String parameter =
                Set.of("objectives", "requirements", "target_audiences").contains(column) ? "array['First', ?]" : "?";
        assertThat(jdbcTemplate.update(
                        "update %s set %s = %s where id = ?".formatted(table, column, parameter),
                        value,
                        rows.get(entity)))
                .isEqualTo(1);
    }

    private static String toSnakeCase(String name) {
        return name.replaceAll("(?<=[a-z])(?=[A-Z])", "_").toLowerCase();
    }

    private void setLectureDetails(String details) {
        jdbcTemplate.update("update lecture set lecture_details = ? where id = ?", details, lectureId);
    }

    private static String linkOf(UUID id) {
        return "https://cdn.example.com/media/" + id;
    }

    private void runAt(LocalDateTime time) {
        setTime(time);
        removal.removeUnused();
    }

    private void expectKept(UUID id) {
        assertThat(media(id)).isNotNull();
        assertThat(media(id).getDeletedAt()).isNull();
        verify(s3Client, never()).deleteObject(fileOf(id));
    }

    private void expectDeleted(UUID id) {
        assertThat(media(id)).isNull();
        verify(s3Client).deleteObject(fileOf(id));
    }

    private static DeleteObjectRequest fileOf(UUID id) {
        return argThat(request -> request != null && request.key().equals("media/" + id));
    }
}
