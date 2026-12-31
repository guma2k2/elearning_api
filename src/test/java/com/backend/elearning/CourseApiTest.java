package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.Answer;
import com.backend.elearning.course.model.Category;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.CourseStatus;
import com.backend.elearning.course.model.ELevel;
import com.backend.elearning.course.model.Lecture;
import com.backend.elearning.course.model.Question;
import com.backend.elearning.course.model.QuestionType;
import com.backend.elearning.course.model.Quiz;
import com.backend.elearning.course.model.Section;
import com.backend.elearning.identity.model.ERole;
import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.model.User;
import com.backend.elearning.learning.model.LearningCourse;
import com.backend.elearning.media.model.EMediaType;
import com.backend.elearning.media.model.StoredMedia;
import com.backend.elearning.order.model.EOrderStatus;
import com.backend.elearning.order.model.Order;
import com.backend.elearning.order.model.OrderDetail;
import com.backend.elearning.review.model.Review;
import com.backend.elearning.review.model.ReviewStatus;
import jakarta.persistence.EntityManager;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.support.TransactionOperations;

/** Calls the real endpoints, with the real security rules, on a new course for each test. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({PostgresTestConfig.class, MailTestConfig.class, PasswordTestConfig.class})
@ActiveProfiles("test")
// Every value that application.yml reads from the environment is fixed, so no real service can be reached.
@TestPropertySource(properties = """
        spring.datasource.username=test
        spring.datasource.password=test
        spring.jpa.hibernate.ddl-auto=create-drop
        spring.cache.type=none
        spring.data.redis.host=localhost
        spring.data.redis.port=1
        spring.mail.host=localhost
        spring.mail.username=test
        spring.mail.password=test
        media.s3.region=ap-southeast-1
        media.s3.bucket=test-bucket
        media.s3.public-base-url=https://cdn.example.com
        media.cloudfront.key-pair-id=placeholder
        media.cloudfront.private-key=placeholder
        oauth2.google.client-id=test
        oauth2.google.client-secret=test
        oauth2.github.client-id=test
        oauth2.github.client-secret=test
        jwt.secret=dGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQ=
        mfa.encryption-key=dGVzdC1rZXktdGVzdC1rZXktdGVzdC1rZXktdGVzdC0=
        payment.vnPay.tmnCode=TESTTMN
        payment.vnPay.secretKey=test-secret
        payment.sePay.apiKey=test-sepay-key
        payment.sePay.bank=TPBank
        payment.sePay.accountNumber=0123499999
        payment.sePay.accountName=NGUYEN VAN A
        payment.vnPay.queryUrl=http://localhost:1
        logging.file.name=
        purchase-retry.interval=1h
        order-expiry.interval=1h
        payment-reconciliation.interval=1h
        unused-media-removal.initial-delay=1h
        """)
abstract class CourseApiTest {

    protected static final String STUDENT_SITE = "http://localhost:3000";
    protected static final String INSTRUCTOR_SITE = "http://instructor.localhost:3000";
    protected static final String ADMIN_SITE = "http://admin.localhost:3000";
    protected static final long UNKNOWN_ID = 999_999L;
    protected static final List<String> CONTENT_TABLES =
            List.of("course", "section", "lecture", "quiz", "question", "answer");

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected EntityManager entityManager;

    @Autowired
    protected TransactionOperations transaction;

    protected String owner;
    protected String otherInstructor;
    protected String enrolledStudent;
    protected String otherStudent;
    protected String slug;
    protected Long courseId;
    protected Long sectionId;
    protected Long lectureId;
    protected Long quizId;

    /** Uploaded by the owner of the course. */
    protected UUID videoId;

    protected Long questionId;

    /** The site where this account can log in. An unknown email counts as a student. */
    protected String siteOf(String email) {
        List<ERole> staffRoles = entityManager
                .createQuery("select u.role from User u where u.email = :email", ERole.class)
                .setParameter("email", email)
                .getResultList();
        if (staffRoles.isEmpty()) {
            return STUDENT_SITE;
        }
        return staffRoles.getFirst() == ERole.ROLE_ADMIN ? ADMIN_SITE : INSTRUCTOR_SITE;
    }

    @BeforeEach
    protected void createCourse() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        owner = "owner-" + suffix;
        otherInstructor = "other-" + suffix;
        enrolledStudent = "student-" + suffix;
        otherStudent = "visitor-" + suffix;
        slug = "Course-" + suffix;
        useIdsAboveTheLongCache();
        transaction.executeWithoutResult(_ -> {
            User instructor = instructor(owner);
            entityManager.persist(instructor);
            entityManager.persist(instructor(otherInstructor));
            Category category = new Category("Category " + suffix);
            category.setPublish(true);
            entityManager.persist(category);
            Course course = Course.builder()
                    .title("Course " + suffix)
                    .slug(slug)
                    .price(200_000L)
                    .level(ELevel.Beginner)
                    .status(CourseStatus.PUBLISHED)
                    .user(instructor)
                    .category(category)
                    .build();
            entityManager.persist(course);
            Section section = Section.builder()
                    .title("Introduction")
                    .number(1)
                    .objective("Basics")
                    .course(course)
                    .build();
            entityManager.persist(section);
            StoredMedia video = video(instructor);
            entityManager.persist(video);
            Lecture lecture = Lecture.builder()
                    .title("First lecture")
                    .number(1.1f)
                    .video(video)
                    .lectureDetails("secret-details")
                    .duration(125)
                    .section(section)
                    .build();
            entityManager.persist(lecture);
            Quiz quiz = Quiz.builder()
                    .title("First quiz")
                    .number(1.2f)
                    .description("Short quiz")
                    .section(section)
                    .build();
            entityManager.persist(quiz);
            Question question = Question.builder()
                    .title("secret-question")
                    .type(QuestionType.SINGLE_CHOICE)
                    .quiz(quiz)
                    .build();
            entityManager.persist(question);
            entityManager.persist(Answer.builder()
                    .answerText("secret-answer")
                    .reason("secret-reason")
                    .correct(true)
                    .question(question)
                    .build());
            Student student = student(enrolledStudent);
            entityManager.persist(student);
            entityManager.persist(student(otherStudent));
            entityManager.persist(
                    LearningCourse.builder().student(student).course(course).build());
            courseId = course.getId();
            sectionId = section.getId();
            lectureId = lecture.getId();
            quizId = quiz.getId();
            videoId = video.getId();
            questionId = question.getId();
        });
    }

    /** Small Long ids are cached objects, so comparing them with == would wrongly look correct. */
    private void useIdsAboveTheLongCache() {
        transaction.executeWithoutResult(_ -> {
            for (String table : CONTENT_TABLES) {
                entityManager
                        .createNativeQuery(
                                "select setval(pg_get_serial_sequence('%1$s', 'id'), greatest(1000, max(id))) from %1$s"
                                        .formatted(table))
                        .getSingleResult();
            }
        });
    }

    protected void updateCourse(Consumer<Course> change) {
        transaction.executeWithoutResult(_ -> change.accept(entityManager.find(Course.class, courseId)));
    }

    protected void enroll(String email) {
        entityManager.persist(LearningCourse.builder()
                .student(findStudent(email))
                .course(entityManager.getReference(Course.class, courseId))
                .build());
    }

    /** A student has one review per course, so tests with several reviews need several students. */
    protected String newStudent() {
        String email = "reviewer-" + UUID.randomUUID();
        transaction.executeWithoutResult(_ -> entityManager.persist(student(email)));
        return email;
    }

    protected Long saveReview(String email, Long course, int stars, ReviewStatus status) {
        return transaction.execute(_ -> {
            Review review = Review.builder()
                    .student(findStudent(email))
                    .course(entityManager.getReference(Course.class, course))
                    .content("Before")
                    .ratingStar(stars)
                    .status(status)
                    .build();
            entityManager.persist(review);
            return review.getId();
        });
    }

    protected void sell(Long id, int times) {
        saveOrderOf(id, times, EOrderStatus.SUCCESS, false);
    }

    /** An order that holds the course several times, to save time. */
    protected void saveOrderOf(Long id, int times, EOrderStatus status, boolean alreadyOwned) {
        transaction.executeWithoutResult(_ -> {
            Order order = Order.builder()
                    .student(findStudent(otherStudent))
                    .status(status)
                    .build();
            entityManager.persist(order);
            for (int i = 0; i < times; i++) {
                entityManager.persist(OrderDetail.builder()
                        .order(order)
                        .course(entityManager.getReference(Course.class, id))
                        .price(0L)
                        .finalPrice(0L)
                        .alreadyOwned(alreadyOwned)
                        .build());
            }
        });
    }

    /** Sends the request while the student's enrollment is written but not committed yet. */
    protected ResultActions sendDuringEnrollment(String email, Callable<ResultActions> request) throws Exception {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            return transaction
                    .execute(_ -> {
                        enroll(email);
                        entityManager.flush();
                        Future<ResultActions> response = executor.submit(request);
                        await().atMost(Duration.ofSeconds(10)).until(response::isDone);
                        return response;
                    })
                    .get();
        }
    }

    /** Makes the change in an open transaction, and checks that the request waits for it. */
    protected ResultActions sendWhileLocked(Runnable change, Callable<ResultActions> request) throws Exception {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            return transaction
                    .execute(_ -> {
                        change.run();
                        entityManager.flush();
                        Future<ResultActions> sent = executor.submit(request);
                        assertThatThrownBy(() -> sent.get(1, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);
                        return sent;
                    })
                    .get();
        }
    }

    /** Returns the number of SQL queries of each request. */
    protected List<Long> countStatements(List<MockHttpServletRequestBuilder> requests) throws Exception {
        Statistics statistics = entityManager
                .getEntityManagerFactory()
                .unwrap(SessionFactory.class)
                .getStatistics();
        statistics.setStatisticsEnabled(true);
        try {
            List<Long> counts = new ArrayList<>();
            for (MockHttpServletRequestBuilder request : requests) {
                statistics.clear();
                mockMvc.perform(request).andExpect(jsonPath("$.status").value("200"));
                counts.add(statistics.getPrepareStatementCount());
            }
            return counts;
        } finally {
            statistics.setStatisticsEnabled(false);
        }
    }

    /** Saves an uploaded video that is in no lecture yet. */
    protected UUID saveVideo(String uploader) {
        return transaction.execute(_ -> {
            StoredMedia video = video(findStaff(uploader));
            entityManager.persist(video);
            return video.getId();
        });
    }

    protected User findStaff(String email) {
        return entityManager
                .createQuery("select u from User u where u.email = :email", User.class)
                .setParameter("email", email)
                .getSingleResult();
    }

    protected Student findStudent(String email) {
        return entityManager
                .createQuery("select s from Student s where s.email = :email", Student.class)
                .setParameter("email", email)
                .getSingleResult();
    }

    protected void expectError(ResultActions result, String expectedStatus, ErrorCode expected) throws Exception {
        expectError(result, expectedStatus, expected.getCode());
    }

    protected void expectError(ResultActions result, String expectedStatus, String expectedCode) throws Exception {
        result.andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(expectedStatus))
                .andExpect(jsonPath("$.data").value(expectedCode));
    }

    private static Student student(String email) {
        return Student.builder()
                .email(email)
                .password("")
                .active(true)
                .emailVerified(true)
                .build();
    }

    private static User instructor(String email) {
        return User.builder()
                .email(email)
                .firstName("In")
                .lastName("Structor")
                .active(true)
                .role(ERole.ROLE_INSTRUCTOR)
                .build();
    }

    private static StoredMedia video(User uploader) {
        return StoredMedia.builder()
                .id(UUID.randomUUID())
                .type(EMediaType.VIDEO)
                .uploadedBy(uploader)
                .fileName("lecture.mp4")
                .contentType("video/mp4")
                .sizeBytes(1000)
                .uploadedAt(Instant.parse("2026-01-01T00:00:00Z"))
                .build();
    }

    /** With the saved account, which videos need, because they belong to its id. */
    protected RequestPostProcessor asStaff(String email) {
        return user(findStaff(email));
    }

    protected static Instant utc(LocalDateTime time) {
        return time.toInstant(ZoneOffset.UTC);
    }

    protected static RequestPostProcessor as(String email, String role) {
        return user(email).roles(role);
    }
}
