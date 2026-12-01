package com.charles.camerafoyer.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.charles.camerafoyer.dto.PersonalVideoDto;
import com.charles.camerafoyer.dto.PersonalVideoDto.Status;
import com.charles.camerafoyer.media.MediaException;
import com.charles.camerafoyer.media.MediaTools;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.concurrent.ExecutorService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

class PersonalVideoServiceTest {

    static final ObjectMapper JSON = JsonMapper.builder().findAndAddModules().build();
    static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-01T10:00:00Z"), ZoneId.of("Europe/Paris"));

    @TempDir
    Path root;

    private final MediaTools media = mock(MediaTools.class);
    private Path perso;
    private PersonalVideoService service;

    @BeforeEach
    void setUp() {
        perso = root.resolve("perso");
        service = service(new SameThreadExecutor());
        when(media.videoCodec(any())).thenReturn("hevc");
        // ffmpeg simule : ecrit un MP4 de 5 octets
        doAnswer(call -> Files.write(call.getArgument(1, Path.class), new byte[5]))
                .when(media)
                .convertToMp4(any(), any(), anyBoolean());
    }

    private PersonalVideoService service(ExecutorService executor) {
        return new PersonalVideoService(root.toString(), media, executor, JSON, CLOCK);
    }

    private static MockMultipartFile file(String name) {
        return new MockMultipartFile("file", name, "video/quicktime", new byte[100]);
    }

    @Test
    void uploadConvertitUneVideoHevcEnH264() {
        PersonalVideoDto sent = service.upload(file("IMG_0042.MOV"), " Combat 1 ", "2026-11-28", "Open de Lyon");

        assertThat(sent.status()).isEqualTo(Status.CONVERTING);
        assertThat(sent.title()).isEqualTo("Combat 1");
        assertThat(sent.originalName()).isEqualTo("IMG_0042.MOV");
        assertThat(sent.uploadedAt()).isEqualTo(Instant.parse("2026-12-01T10:00:00Z"));
        verify(media).convertToMp4(eq(perso.resolve(sent.id() + ".source.mov")), any(), eq(true));

        PersonalVideoDto saved = service.findAll().get(0);
        assertThat(saved.status()).isEqualTo(Status.READY);
        assertThat(saved.size()).isEqualTo(5);
        assertThat(saved.competition()).isEqualTo("Open de Lyon");
        assertThat(service.file(sent.id())).isEqualTo(perso.resolve(sent.id() + ".mp4"));
        assertThat(perso.resolve(sent.id() + ".source.mov")).doesNotExist();
        assertThat(perso.resolve(sent.id() + ".part")).doesNotExist();
    }

    @Test
    void uneVideoH264EstSeulementRemiseAuFormatMp4() {
        when(media.videoCodec(any())).thenReturn("h264");

        service.upload(file("video.mp4"), "Podium", "2026-11-28", "");

        verify(media).convertToMp4(any(), any(), eq(false));
        assertThat(service.findAll().get(0).competition()).isNull();
    }

    @Test
    void conversionEnEchecMarqueLaVideoEnErreur() {
        doThrow(new MediaException("fichier corrompu")).when(media).convertToMp4(any(), any(), anyBoolean());

        PersonalVideoDto sent = service.upload(file("video.m4v"), "Combat", "2026-11-28", null);

        assertThat(service.findAll().get(0).status()).isEqualTo(Status.FAILED);
        assertThatThrownBy(() -> service.file(sent.id())).isInstanceOf(VideoNotFoundException.class);
    }

    @Test
    void refuseLesFormatsEtLesChampsInvalides() {
        assertThatThrownBy(() -> service.upload(file("video.avi"), "Titre", "2026-11-28", null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.upload(file("sans-extension"), "Titre", "2026-11-28", null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.upload(file("v.mp4"), "  ", "2026-11-28", null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.upload(file("v.mp4"), "Titre", "28/11/2026", null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.upload(file("v.mp4"), "x".repeat(121), "2026-11-28", null))
                .isInstanceOf(IllegalArgumentException.class);
        verify(media, never()).convertToMp4(any(), any(), anyBoolean());
    }

    @Test
    void listeDeLaPlusRecenteALaPlusAnciennepuisParTitre() {
        service.upload(file("a.mp4"), "b combat", "2026-11-01", null);
        service.upload(file("a.mp4"), "Finale", "2026-11-28", null);
        service.upload(file("a.mp4"), "A combat", "2026-11-01", null);

        assertThat(service.findAll())
                .extracting(PersonalVideoDto::title)
                .containsExactly("Finale", "A combat", "b combat");
    }

    @Test
    void sansDossierLaListeEstVide() {
        assertThat(service.findAll()).isEmpty();
    }

    @Test
    void supprimeLaVideoEtTousSesFichiers() throws IOException {
        PersonalVideoDto sent = service.upload(file("a.mov"), "Combat", "2026-11-28", null);
        Files.write(perso.resolve("autre.json"), "{}".getBytes());

        service.delete(sent.id());

        assertThat(service.findAll()).isEmpty();
        assertThat(perso.resolve(sent.id() + ".mp4")).doesNotExist();
        assertThat(perso.resolve(sent.id() + ".json")).doesNotExist();
        assertThat(perso.resolve("autre.json")).exists();
        assertThatThrownBy(() -> service.delete(sent.id())).isInstanceOf(VideoNotFoundException.class);
    }

    @Test
    void refuseUnIdentifiantQuiNestPasUnUuid() {
        assertThatThrownBy(() -> service.delete("../gardees")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.file(null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void reprendAuDemarrageLesConversionsInterrompues() {
        // Upload accepte, mais la conversion n'a jamais tourne (serveur redemarre)
        PersonalVideoService interrupted = service(mock(ExecutorService.class));
        PersonalVideoDto sent = interrupted.upload(file("a.mov"), "Combat", "2026-11-28", null);
        assertThat(interrupted.findAll().get(0).status()).isEqualTo(Status.CONVERTING);

        service.resumeConversions();

        assertThat(service.file(sent.id())).exists();
    }

    @Test
    void convertirUneVideoInconnueNeFaitRien() {
        service.convert("00000000-0000-0000-0000-000000000000");

        verify(media, never()).convertToMp4(any(), any(), anyBoolean());
    }

    @Test
    void ignoreUneFicheIllisible() throws IOException {
        Files.createDirectories(perso);
        Files.writeString(perso.resolve("00000000-0000-0000-0000-000000000000.json"), "pas du json");

        assertThat(service.findAll()).isEmpty();
    }

    @Test
    void laDateEstLueAuFormatIso() {
        service.upload(file("a.mp4"), "Combat", "2026-02-28", null);

        assertThat(service.findAll().get(0).date()).isEqualTo(LocalDate.of(2026, 2, 28));
    }
}
