package com.charles.camerafoyer.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.charles.camerafoyer.media.MediaTools;
import com.charles.camerafoyer.service.PersonalVideoService;
import com.charles.camerafoyer.service.SameThreadExecutor;
import com.charles.camerafoyer.service.ThumbnailService;
import com.fasterxml.jackson.databind.json.JsonMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.concurrent.ExecutorService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

class PersonalVideoControllerTest {

    @TempDir
    Path data;

    private final MediaTools media = mock(MediaTools.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        when(media.videoCodec(any())).thenReturn("h264");
        doAnswer(call -> Files.write(call.getArgument(1, Path.class), new byte[3]))
                .when(media)
                .convertToMp4(any(), any(), anyBoolean());
        mvc = mvc(new SameThreadExecutor());
    }

    private MockMvc mvc(ExecutorService executor) {
        PersonalVideoService service = new PersonalVideoService(
                data.toString(),
                media,
                executor,
                JsonMapper.builder().findAndAddModules().build(),
                Clock.systemUTC());
        return MockMvcBuilders.standaloneSetup(
                        new PersonalVideoController(service, new ThumbnailService(data.toString(), media)))
                .setControllerAdvice(new ApiExceptionHandler())
                .build();
    }

    private static MockMultipartFile video(String name) {
        return new MockMultipartFile("file", name, "video/mp4", new byte[10]);
    }

    private String upload(MockMvc target) throws Exception {
        String body = target.perform(multipart("/api/personal")
                        .file(video("combat.mp4"))
                        .param("title", "Combat 1")
                        .param("date", "2026-11-28")
                        .param("competition", "Open de Lyon"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Combat 1"))
                .andExpect(jsonPath("$.date").value("2026-11-28"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return JsonMapper.builder().build().readTree(body).get("id").asText();
    }

    @Test
    void uploadPuisListe() throws Exception {
        upload(mvc);

        mvc.perform(get("/api/personal"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].status").value("READY"))
                .andExpect(jsonPath("$[0].competition").value("Open de Lyon"));
    }

    @Test
    void uploadDUnFormatRefuseRenvoie400() throws Exception {
        mvc.perform(multipart("/api/personal")
                        .file(video("combat.avi"))
                        .param("title", "Combat")
                        .param("date", "2026-11-28"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    void thumbnailDUneVideoPrete() throws Exception {
        String id = upload(mvc);
        when(media.durationSeconds(any())).thenReturn(8.0);
        doAnswer(call -> Files.write(call.getArgument(2, Path.class), new byte[] {4}))
                .when(media)
                .extractFrame(any(), anyDouble(), any());

        mvc.perform(get("/api/personal/" + id + "/thumbnail"))
                .andExpect(status().isOk())
                .andExpect(content().bytes(new byte[] {4}));
    }

    @Test
    void pasDeVignettePendantLaConversion() throws Exception {
        MockMvc converting = mvc(mock(ExecutorService.class));
        String id = upload(converting);

        converting.perform(get("/api/personal/" + id + "/thumbnail")).andExpect(status().isNotFound());
    }

    @Test
    void deleteRenvoie204() throws Exception {
        String id = upload(mvc);

        mvc.perform(delete("/api/personal/" + id)).andExpect(status().isNoContent());

        assertThat(data.resolve("perso/" + id + ".mp4")).doesNotExist();
        mvc.perform(delete("/api/personal/" + id)).andExpect(status().isNotFound());
    }

    @Test
    void fichierTropGrosRenvoie413() {
        assertThat(new ApiExceptionHandler()
                        .handleTooLarge(new MaxUploadSizeExceededException(4L << 30))
                        .getStatusCode())
                .isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE);
    }
}
