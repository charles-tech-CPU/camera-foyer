package com.charles.camerafoyer.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.charles.camerafoyer.media.MediaTools;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ThumbnailServiceTest {

    @TempDir
    Path root;

    private final MediaTools media = mock(MediaTools.class);
    private ThumbnailService service;
    private Path video;

    @BeforeEach
    void setUp() throws IOException {
        service = new ThumbnailService(root.toString(), media);
        video = Files.write(root.resolve("2026-11-30.mp4"), new byte[10]);
        when(media.durationSeconds(any())).thenReturn(600.0);
        // ffmpeg simule : ecrit un faux JPEG a l'emplacement demande
        doAnswer(call -> Files.write(call.getArgument(2, Path.class), new byte[] {1, 2, 3}))
                .when(media)
                .extractFrame(any(), anyDouble(), any());
    }

    private Path thumbs() {
        return root.resolve("vignettes");
    }

    @Test
    void creeLaVignetteAvecLImageDuMilieu() {
        Path thumb = service.thumbnail("jours-2026-11-30", video);

        assertThat(thumb).isEqualTo(thumbs().resolve("jours-2026-11-30.jpg")).hasBinaryContent(new byte[] {1, 2, 3});
        verify(media).extractFrame(eq(video), eq(300.0), any());
        assertThat(thumbs().resolve("jours-2026-11-30.tmp.jpg")).doesNotExist();
    }

    @Test
    void reutiliseLaVignetteEnCache() {
        service.thumbnail("jours-2026-11-30", video);
        service.thumbnail("jours-2026-11-30", video);

        verify(media, times(1)).extractFrame(any(), anyDouble(), any());
    }

    @Test
    void refaitLaVignetteSiLaVideoEstPlusRecente() throws IOException {
        Path thumb = service.thumbnail("jours-2026-11-30", video);
        Files.setLastModifiedTime(thumb, FileTime.from(Instant.parse("2026-01-01T00:00:00Z")));

        service.thumbnail("jours-2026-11-30", video);

        verify(media, times(2)).extractFrame(any(), anyDouble(), any());
    }

    @Test
    void refuseUneCleQuiPourraitSortirDuDossier() {
        assertThatThrownBy(() -> service.thumbnail("../2026-11-30", video))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.thumbnail("jours-2026-11-30.mp4", video))
                .isInstanceOf(IllegalArgumentException.class);
        verify(media, never()).extractFrame(any(), anyDouble(), any());
    }

    @Test
    void supprimeUneVignette() {
        Path thumb = service.thumbnail("jours-2026-11-30", video);

        service.delete("jours-2026-11-30");
        service.delete("jours-2026-11-29");

        assertThat(thumb).doesNotExist();
    }

    @Test
    void retainOnlySupprimeLesVignettesOrphelinesDeLaCategorie() throws IOException {
        Files.createDirectories(thumbs());
        Files.write(thumbs().resolve("jours-2026-11-29.jpg"), new byte[1]);
        Files.write(thumbs().resolve("jours-2026-11-30.jpg"), new byte[1]);
        Files.write(thumbs().resolve("gardees-2026-11-01.jpg"), new byte[1]);
        Files.write(thumbs().resolve("notes.txt"), new byte[1]);

        service.retainOnly("jours", Set.of("jours-2026-11-30"));

        assertThat(thumbs().resolve("jours-2026-11-29.jpg")).doesNotExist();
        assertThat(thumbs().resolve("jours-2026-11-30.jpg")).exists();
        assertThat(thumbs().resolve("gardees-2026-11-01.jpg")).exists();
        assertThat(thumbs().resolve("notes.txt")).exists();
    }

    @Test
    void retainOnlySansDossierNeFaitRien() {
        service.retainOnly("jours", Set.of());

        assertThat(thumbs()).doesNotExist();
    }
}
