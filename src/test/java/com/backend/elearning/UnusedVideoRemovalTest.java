package com.backend.elearning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.course.model.CourseStatus;
import com.backend.elearning.media.internal.UnusedMediaRemoval;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;

/** Deleting unused videos (spec 016, part A3). */
class UnusedVideoRemovalTest extends VideoApiTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2027, 1, 10, 12, 0);

    @Autowired
    private UnusedMediaRemoval removal;

    private RequestPostProcessor instructor;

    @BeforeEach
    void setUp() {
        instructor = asStaff(owner);
        setTime(NOW);
        updateCourse(course -> course.setStatus(CourseStatus.UNPUBLISHED));
    }

    @Test
    void aVideoIsDeletedOnceItWasUnusedForADay() {
        UUID unused = saveVideo(owner);

        runAt(NOW);
        runAt(NOW.plusDays(1).minusSeconds(1));
        expectKept(unused);

        runAt(NOW.plusDays(1));
        expectDeleted(unused);
        expectKept(videoId);
    }

    @Test
    void unfinishedReplacedAndDeletedOnesAreRemovedButNotSharedOnes() throws Exception {
        UUID unfinished = startUpload(instructor);
        UUID replaced = videoId;
        UUID current = saveVideo(owner);
        putIntoLecture(current);
        UUID shared = saveVideo(owner);
        Long first = createLecture(shared);
        createLecture(shared);
        UUID ofDeletedLecture = saveVideo(owner);
        Long deleted = createLecture(ofDeletedLecture);
        for (Long id : new Long[] {first, deleted}) {
            send(HttpMethod.DELETE, LECTURES + "/" + id, "", instructor)
                    .andExpect(jsonPath("$.status").value("204"));
        }

        runAt(NOW);
        runAt(NOW.plusDays(1));

        expectDeleted(unfinished);
        expectDeleted(replaced);
        expectDeleted(ofDeletedLecture);
        expectKept(current);
        expectKept(shared);
    }

    @Test
    void usingAVideoAgainStartsTheCountFromZero() throws Exception {
        UUID video = saveVideo(owner);
        runAt(NOW);

        putIntoLecture(video);
        putIntoLecture(videoId);
        runAt(NOW.plusHours(25));
        expectKept(video);

        runAt(NOW.plusHours(48));
        expectKept(video);
        runAt(NOW.plusHours(49));
        expectDeleted(video);
    }

    @Test
    void anS3FailureIsTriedAgainAndDoesNotStopOthers() throws Exception {
        UUID failing = saveVideo(owner);
        UUID other = saveVideo(owner);
        doThrow(S3Exception.builder().statusCode(500).build()).when(s3Client).deleteObject(fileOf(failing));
        runAt(NOW);

        runAt(NOW.plusDays(1));

        expectDeleted(other);
        assertThat(video(failing).getDeletedAt()).isNotNull();
        expectError(changeLecture(lectureId, "Changed", quoted(failing), instructor), "400", ErrorCode.VIDEO_NOT_FOUND);
        expectError(complete(failing, instructor), "400", ErrorCode.VIDEO_NOT_FOUND);

        doReturn(DeleteObjectResponse.builder().build()).when(s3Client).deleteObject(fileOf(failing));
        runAt(NOW.plusDays(1).plusHours(1));
        assertThat(video(failing)).isNull();
    }

    @Test
    void theJobWaitsForALectureThatTakesTheVideo() throws Exception {
        UUID video = unusedForADay();

        sendWhileLocked(
                () -> {
                    entityManager
                            .createNativeQuery("select id from media where id = :id for update")
                            .setParameter("id", video)
                            .getSingleResult();
                    entityManager
                            .createNativeQuery("update lecture set video_id = :video where id = :id")
                            .setParameter("video", video)
                            .setParameter("id", lectureId)
                            .executeUpdate();
                },
                () -> {
                    removal.removeUnused();
                    return null;
                });

        expectKept(video);
        assertThat(lecture().getVideoId()).isEqualTo(video);
    }

    @Test
    void aLectureWaitsForTheDeletionAndIsRefused() throws Exception {
        UUID video = unusedForADay();

        expectError(
                sendWhileLocked(
                        () -> entityManager
                                .createNativeQuery("update media set deleted_at = now() where id = :id")
                                .setParameter("id", video)
                                .executeUpdate(),
                        () -> changeLecture(lectureId, "Changed", quoted(video), instructor)),
                "400",
                ErrorCode.VIDEO_NOT_FOUND);
        assertThat(lecture().getVideoId()).isEqualTo(videoId);
    }

    @Test
    void aVideoIsNeverBothInALectureAndDeleted() throws Exception {
        for (int i = 0; i < 15; i++) {
            UUID video = unusedForADay();
            String title = "Round " + i;
            try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
                Future<?> removed = executor.submit(removal::removeUnused);
                Future<String> saved = executor.submit(() -> changeLecture(lectureId, title, quoted(video), instructor)
                        .andReturn()
                        .getResponse()
                        .getContentAsString());
                removed.get(30, TimeUnit.SECONDS);
                String response = saved.get(30, TimeUnit.SECONDS);
                if (JsonPath.read(response, "$.status").equals("200")) {
                    expectKept(video);
                    assertThat(lecture().getVideoId()).isEqualTo(video);
                } else {
                    assertThat(JsonPath.<String>read(response, "$.data")).isEqualTo("video_not_found");
                    expectDeleted(video);
                    assertThat(lecture().getTitle()).isNotEqualTo(title);
                }
            }
        }
    }

    private UUID unusedForADay() {
        UUID video = saveVideo(owner);
        transaction.executeWithoutResult(_ -> video(video).setUnusedSince(utc(NOW.minusDays(1))));
        return video;
    }

    private void runAt(LocalDateTime time) {
        setTime(time);
        removal.removeUnused();
    }

    private void putIntoLecture(UUID video) throws Exception {
        changeLecture(lectureId, "Changed", quoted(video), instructor)
                .andExpect(jsonPath("$.status").value("200"));
    }

    private Long createLecture(UUID video) throws Exception {
        String response = send(HttpMethod.POST, LECTURES, lectureBody("Added", quoted(video)), instructor)
                .andReturn()
                .getResponse()
                .getContentAsString();
        return JsonPath.<Number>read(response, "$.data.id").longValue();
    }

    private void expectKept(UUID id) {
        assertThat(video(id)).isNotNull();
        assertThat(video(id).getDeletedAt()).isNull();
        verify(s3Client, never()).deleteObject(fileOf(id));
    }

    private void expectDeleted(UUID id) {
        assertThat(video(id)).isNull();
        verify(s3Client).deleteObject(fileOf(id));
    }

    private static DeleteObjectRequest fileOf(UUID id) {
        return argThat(request -> request != null && request.key().equals("videos/" + id));
    }
}
