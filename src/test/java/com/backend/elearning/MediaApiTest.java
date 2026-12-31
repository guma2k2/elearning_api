package com.backend.elearning;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.backend.elearning.media.model.EMediaType;
import com.backend.elearning.media.model.StoredMedia;
import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Shared steps for images and files (spec 019). */
abstract class MediaApiTest extends VideoApiTest {

    protected static final String MEDIAS = "/api/v1/medias";

    protected ResultActions uploadDirectly(EMediaType type, String contentType, int size, RequestPostProcessor caller)
            throws Exception {
        return mockMvc.perform(multipart(MEDIAS)
                .file(new MockMultipartFile("file", "a", contentType, new byte[size]))
                .param("type", type.name())
                .with(caller));
    }

    protected ResultActions requestMediaUpload(
            EMediaType type, String contentType, long size, RequestPostProcessor caller) throws Exception {
        return send(HttpMethod.POST, MEDIAS + "/presigned-upload", """
                {"type": "%s", "content_type": "%s", "content_length": %d}""".formatted(type, contentType, size), caller);
    }

    protected UUID saveImage() {
        return saveMedia(EMediaType.IMAGE, "image/png", 1000);
    }

    protected UUID saveMedia(EMediaType type, String contentType, long size) {
        UUID id = UUID.randomUUID();
        transaction.executeWithoutResult(_ -> entityManager.persist(StoredMedia.builder()
                .id(id)
                .type(type)
                .contentType(contentType)
                .sizeBytes(size)
                .build()));
        return id;
    }

    protected ResultActions deleteMedia(UUID id) throws Exception {
        return send(HttpMethod.DELETE, MEDIAS + "/" + id, "", ADMIN);
    }

    protected StoredMedia media(UUID id) {
        return entityManager.find(StoredMedia.class, id);
    }

    protected static UUID idOf(ResultActions response) throws Exception {
        String body = response.andExpect(jsonPath("$.status").value("200"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return UUID.fromString(JsonPath.read(body, "$.data.id"));
    }
}
