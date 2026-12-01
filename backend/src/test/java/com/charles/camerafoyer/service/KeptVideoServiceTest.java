package com.charles.camerafoyer.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.charles.camerafoyer.dto.VideoDto;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class KeptVideoServiceTest {

    @TempDir
    Path root;

    private Path daily;
    private Path kept;
    private KeptVideoService service;

    @BeforeEach
    void setUp() throws IOException {
        daily = Files.createDirectory(root.resolve("jours"));
        kept = root.resolve("data/gardees");
        // Aujourd'hui : 10/10/2026 a Paris
        RetentionPolicy retention =
                new RetentionPolicy(7, Clock.fixed(Instant.parse("2026-10-10T10:00:00Z"), ZoneId.of("Europe/Paris")));
        service = new KeptVideoService(
                new VideoService(daily.toString()), root.resolve("data").toString(), retention);
    }

    @Test
    void garderDeplaceLaVideoHorsDuDossierPurge() throws IOException {
        Files.write(daily.resolve("2026-10-09.mp4"), new byte[42]);

        VideoDto video = service.keep("2026-10-09");

        assertThat(video).isEqualTo(new VideoDto(LocalDate.of(2026, 10, 9), 42));
        assertThat(daily.resolve("2026-10-09.mp4")).doesNotExist();
        assertThat(kept.resolve("2026-10-09.mp4")).hasSize(42);
        assertThat(kept.resolve("2026-10-09.mp4.part")).doesNotExist();
        assertThat(service.findAll()).containsExactly(video);
        assertThat(service.file("2026-10-09")).isEqualTo(kept.resolve("2026-10-09.mp4"));
    }

    @Test
    void garderUneVideoAbsenteEstUne404() {
        assertThatThrownBy(() -> service.keep("2026-10-09")).isInstanceOf(VideoNotFoundException.class);
    }

    @Test
    void neplusGarderUneVideoRecenteLaRemetDansLesVideosDuJour() throws IOException {
        Files.write(daily.resolve("2026-10-03.mp4"), new byte[5]);
        service.keep("2026-10-03");

        // Le cron (-mtime +7) laisse la video du 03/10 jusqu'au 11/10 inclus
        assertThat(service.unkeep("2026-10-03")).isFalse();

        assertThat(daily.resolve("2026-10-03.mp4")).exists();
        assertThat(kept.resolve("2026-10-03.mp4")).doesNotExist();
    }

    @Test
    void neplusGarderUneVideoTropAncienneLaSupprime() throws IOException {
        // Video du 01/10 : disponible jusqu'au 09/10, le cron l'aurait deja supprimee le 10/10
        Files.write(daily.resolve("2026-10-01.mp4"), new byte[5]);
        service.keep("2026-10-01");

        assertThat(service.unkeep("2026-10-01")).isTrue();

        assertThat(daily.resolve("2026-10-01.mp4")).doesNotExist();
        assertThat(kept.resolve("2026-10-01.mp4")).doesNotExist();
    }

    @Test
    void neplusGarderEnConflitAvecUneVideoDuJourEstRefuse() throws IOException {
        Files.write(daily.resolve("2026-10-09.mp4"), new byte[5]);
        service.keep("2026-10-09");
        Files.write(daily.resolve("2026-10-09.mp4"), new byte[3]);

        assertThatThrownBy(() -> service.unkeep("2026-10-09")).isInstanceOf(ConflictException.class);
        assertThat(kept.resolve("2026-10-09.mp4")).hasSize(5);
    }

    @Test
    void supprimeUneVideoGardee() throws IOException {
        Files.write(daily.resolve("2026-10-09.mp4"), new byte[5]);
        service.keep("2026-10-09");

        service.delete("2026-10-09");

        assertThat(kept.resolve("2026-10-09.mp4")).doesNotExist();
        assertThatThrownBy(() -> service.delete("2026-10-09")).isInstanceOf(VideoNotFoundException.class);
    }

    @Test
    void laTimelineSuitSaVideo() throws IOException {
        Files.write(daily.resolve("2026-10-09.mp4"), new byte[5]);
        Files.writeString(daily.resolve("2026-10-09.json"), "{}");

        service.keep("2026-10-09");
        assertThat(daily.resolve("2026-10-09.json")).doesNotExist();
        assertThat(kept.resolve("2026-10-09.json")).exists();
        assertThat(service.timeline("2026-10-09")).isEqualTo(kept.resolve("2026-10-09.json"));

        service.unkeep("2026-10-09");
        assertThat(daily.resolve("2026-10-09.json")).exists();
        assertThat(kept.resolve("2026-10-09.json")).doesNotExist();
    }
}
