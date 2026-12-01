package com.charles.camerafoyer.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.charles.camerafoyer.media.MediaTools;
import com.charles.camerafoyer.service.KeptVideoService;
import com.charles.camerafoyer.service.RetentionPolicy;
import com.charles.camerafoyer.service.ThumbnailService;
import com.charles.camerafoyer.service.TimelineReader;
import com.charles.camerafoyer.service.VideoService;
import com.fasterxml.jackson.databind.json.JsonMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class KeptVideoControllerTest {

    @TempDir
    Path videos;

    @TempDir
    Path data;

    private final MediaTools media = mock(MediaTools.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() throws IOException {
        Path kept = Files.createDirectories(data.resolve("gardees"));
        Files.write(kept.resolve("2026-09-01.mp4"), new byte[10]);
        Files.write(kept.resolve("2026-10-08.mp4"), new byte[20]);
        RetentionPolicy retention =
                new RetentionPolicy(7, Clock.fixed(Instant.parse("2026-10-10T10:00:00Z"), ZoneId.of("Europe/Paris")));
        KeptVideoService service =
                new KeptVideoService(new VideoService(videos.toString()), data.toString(), retention);
        mvc = MockMvcBuilders.standaloneSetup(new KeptVideoController(
                        service,
                        new ThumbnailService(data.toString(), media),
                        new TimelineReader(JsonMapper.builder().build())))
                .setControllerAdvice(new ApiExceptionHandler())
                .build();
    }

    @Test
    void listeLesVideosGardeesSansDateDePurge() throws Exception {
        mvc.perform(get("/api/kept"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].date").value("2026-10-08"))
                .andExpect(jsonPath("$[0].purgeDate").doesNotExist());
    }

    @Test
    void thumbnailDUneVideoGardee() throws Exception {
        when(media.durationSeconds(any())).thenReturn(4.0);
        doAnswer(call -> Files.write(call.getArgument(2, Path.class), new byte[] {9}))
                .when(media)
                .extractFrame(any(), anyDouble(), any());

        mvc.perform(get("/api/kept/2026-10-08/thumbnail"))
                .andExpect(status().isOk())
                .andExpect(content().bytes(new byte[] {9}));
        assertThat(data.resolve("vignettes/gardees-2026-10-08.jpg")).exists();
    }

    @Test
    void unkeepRemetLaVideoRecenteDansLesVideosDuJour() throws Exception {
        mvc.perform(post("/api/kept/2026-10-08/unkeep"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deleted").value(false));

        assertThat(videos.resolve("2026-10-08.mp4")).exists();
    }

    @Test
    void unkeepSupprimeLaVideoTropAncienne() throws Exception {
        mvc.perform(post("/api/kept/2026-09-01/unkeep"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deleted").value(true));

        assertThat(videos.resolve("2026-09-01.mp4")).doesNotExist();
        assertThat(data.resolve("gardees/2026-09-01.mp4")).doesNotExist();
    }

    @Test
    void deleteSupprimeLaVideoGardee() throws Exception {
        mvc.perform(delete("/api/kept/2026-10-08")).andExpect(status().isNoContent());
        mvc.perform(delete("/api/kept/2026-10-08")).andExpect(status().isNotFound());
    }

    @Test
    void timelineDUneVideoGardee() throws Exception {
        Files.writeString(
                data.resolve("gardees/2026-10-08.json"),
                "{\"clips\":[{\"event\":1,\"start\":\"10:00:00\",\"offset\":0,\"duration\":20}]}");

        mvc.perform(get("/api/kept/2026-10-08/timeline"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.events[0].end").value("10:00:20"));
        mvc.perform(get("/api/kept/2026-10-01/timeline")).andExpect(status().isNotFound());
    }
}
