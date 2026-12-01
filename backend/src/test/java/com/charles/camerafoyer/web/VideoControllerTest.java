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

import com.charles.camerafoyer.media.MediaException;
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

/** Routes HTTP de bout en bout sur un vrai dossier temporaire (codes de retour, JSON). */
class VideoControllerTest {

    @TempDir
    Path videos;

    @TempDir
    Path data;

    private final MediaTools media = mock(MediaTools.class);

    private MockMvc mvc;

    @BeforeEach
    void setUp() throws IOException {
        Files.write(videos.resolve("2026-10-08.mp4"), new byte[1024]);
        Files.write(videos.resolve("2026-10-09.mp4"), new byte[2048]);
        VideoService daily = new VideoService(videos.toString());
        RetentionPolicy retention =
                new RetentionPolicy(7, Clock.fixed(Instant.parse("2026-10-10T10:00:00Z"), ZoneId.of("Europe/Paris")));
        mvc = MockMvcBuilders.standaloneSetup(new VideoController(
                        daily,
                        new ThumbnailService(data.toString(), media),
                        new KeptVideoService(daily, data.toString(), retention),
                        retention,
                        new TimelineReader(JsonMapper.builder().build())))
                .setControllerAdvice(new ApiExceptionHandler())
                .build();
    }

    @Test
    void getRenvoieDateEtTailleDuPlusRecentAuPlusAncien() throws Exception {
        mvc.perform(get("/api/videos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].date").value("2026-10-09"))
                .andExpect(jsonPath("$[0].size").value(2048))
                .andExpect(jsonPath("$[0].purgeDate").value("2026-10-17"))
                .andExpect(jsonPath("$[1].date").value("2026-10-08"))
                .andExpect(jsonPath("$[1].size").value(1024));
    }

    @Test
    void deleteRenvoie204PuisLeFichierAdisparu() throws Exception {
        mvc.perform(delete("/api/videos/2026-10-09")).andExpect(status().isNoContent());

        assertThat(videos.resolve("2026-10-09.mp4")).doesNotExist();
    }

    @Test
    void deleteDUneVideoAbsenteRenvoie404() throws Exception {
        mvc.perform(delete("/api/videos/2026-10-01"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    void deleteAvecUneDateInvalideRenvoie400() throws Exception {
        mvc.perform(delete("/api/videos/{date}", "..%2F2026-10-09")).andExpect(status().isBadRequest());
        mvc.perform(delete("/api/videos/2026-10-9")).andExpect(status().isBadRequest());

        assertThat(videos.resolve("2026-10-09.mp4")).exists();
    }

    @Test
    void thumbnailRenvoieUnJpeg() throws Exception {
        when(media.durationSeconds(any())).thenReturn(10.0);
        doAnswer(call -> Files.write(call.getArgument(2, Path.class), new byte[] {7, 8}))
                .when(media)
                .extractFrame(any(), anyDouble(), any());

        mvc.perform(get("/api/videos/2026-10-09/thumbnail"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/jpeg"))
                .andExpect(content().bytes(new byte[] {7, 8}));
    }

    @Test
    void thumbnailDUneVideoAbsenteRenvoie404() throws Exception {
        mvc.perform(get("/api/videos/2026-10-01/thumbnail")).andExpect(status().isNotFound());
    }

    @Test
    void thumbnailRenvoie503SiFfmpegEchoue() throws Exception {
        when(media.durationSeconds(any())).thenThrow(new MediaException("ffprobe absent"));

        mvc.perform(get("/api/videos/2026-10-09/thumbnail")).andExpect(status().isServiceUnavailable());
    }

    @Test
    void listerSupprimeLesVignettesDesVideosPurgees() throws Exception {
        Path thumbs = Files.createDirectories(data.resolve("vignettes"));
        Files.write(thumbs.resolve("jours-2026-10-01.jpg"), new byte[1]);
        Files.write(thumbs.resolve("jours-2026-10-09.jpg"), new byte[1]);

        mvc.perform(get("/api/videos")).andExpect(status().isOk());

        assertThat(thumbs.resolve("jours-2026-10-01.jpg")).doesNotExist();
        assertThat(thumbs.resolve("jours-2026-10-09.jpg")).exists();
    }

    @Test
    void keepDeplaceLaVideoDansLesVideosGardees() throws Exception {
        mvc.perform(post("/api/videos/2026-10-09/keep"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.date").value("2026-10-09"))
                .andExpect(jsonPath("$.size").value(2048))
                .andExpect(jsonPath("$.purgeDate").doesNotExist());

        assertThat(videos.resolve("2026-10-09.mp4")).doesNotExist();
        assertThat(data.resolve("gardees/2026-10-09.mp4")).hasSize(2048);
    }

    @Test
    void keepDUneVideoDejaGardeeRenvoie409() throws Exception {
        Files.createDirectories(data.resolve("gardees"));
        Files.write(data.resolve("gardees/2026-10-09.mp4"), new byte[1]);

        mvc.perform(post("/api/videos/2026-10-09/keep")).andExpect(status().isConflict());

        assertThat(videos.resolve("2026-10-09.mp4")).exists();
    }

    @Test
    void timelineRegroupeLesClipsParEvenement() throws Exception {
        Files.writeString(videos.resolve("2026-10-09.json"), """
                {"date":"2026-10-09","clips":[
                  {"event":8,"start":"05:38:23","offset":0.0,"duration":60.0},
                  {"event":8,"start":"05:39:23","offset":60.0,"duration":30.5},
                  {"event":9,"start":"06:17:41","offset":90.5,"duration":45.0}]}
                """);

        mvc.perform(get("/api/videos/2026-10-09/timeline"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(true))
                .andExpect(jsonPath("$.events.length()").value(2))
                .andExpect(jsonPath("$.events[0].start").value("05:38:23"))
                .andExpect(jsonPath("$.events[0].end").value("05:39:53"))
                .andExpect(jsonPath("$.events[0].offset").value(0.0))
                .andExpect(jsonPath("$.events[0].duration").value(90.5))
                .andExpect(jsonPath("$.events[1].start").value("06:17:41"))
                .andExpect(jsonPath("$.events[1].offset").value(90.5));
    }

    @Test
    void timelineAbsenteEstIndisponible() throws Exception {
        mvc.perform(get("/api/videos/2026-10-08/timeline"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(false))
                .andExpect(jsonPath("$.events.length()").value(0));
        mvc.perform(get("/api/videos/2026-10-01/timeline")).andExpect(status().isNotFound());
    }

    @Test
    void deleteSupprimeAussiLaTimeline() throws Exception {
        Files.writeString(videos.resolve("2026-10-09.json"), "{}");

        mvc.perform(delete("/api/videos/2026-10-09")).andExpect(status().isNoContent());

        assertThat(videos.resolve("2026-10-09.json")).doesNotExist();
    }
}
