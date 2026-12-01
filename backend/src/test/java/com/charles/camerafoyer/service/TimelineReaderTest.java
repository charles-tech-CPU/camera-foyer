package com.charles.camerafoyer.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.charles.camerafoyer.dto.TimelineDto;
import com.charles.camerafoyer.dto.TimelineDto.MotionEvent;
import com.fasterxml.jackson.databind.json.JsonMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TimelineReaderTest {

    @TempDir
    Path dir;

    private final TimelineReader reader =
            new TimelineReader(JsonMapper.builder().build());

    @Test
    void regroupeLesClipsConsecutifsDUnMemeEvenement() {
        // Motion recommence a 1 apres un redemarrage : l'evenement 1 du soir est distinct de celui du matin
        List<MotionEvent> events = TimelineReader.group(List.of(
                new TimelineReader.Clip(1, "08:00:00", 0, 60),
                new TimelineReader.Clip(1, "08:01:00", 60, 10),
                new TimelineReader.Clip(2, "12:30:00", 70, 15.5),
                new TimelineReader.Clip(1, "23:59:50", 85.5, 20)));

        assertThat(events)
                .containsExactly(
                        new MotionEvent("08:00:00", "08:01:10", 0, 70),
                        new MotionEvent("12:30:00", "12:30:15", 70, 15.5),
                        new MotionEvent("23:59:50", "00:00:10", 85.5, 20));
    }

    @Test
    void fichierAbsentOuIllisibleDonneUneTimelineIndisponible() throws IOException {
        assertThat(reader.read(dir.resolve("absent.json"))).isEqualTo(TimelineDto.unavailable());

        Path broken = Files.writeString(dir.resolve("casse.json"), "{pas du json");
        assertThat(reader.read(broken).available()).isFalse();

        Path badTime = Files.writeString(
                dir.resolve("heure.json"),
                "{\"clips\":[{\"event\":1,\"start\":\"25:00:00\",\"offset\":0,\"duration\":1}]}");
        assertThat(reader.read(badTime).available()).isFalse();
    }

    @Test
    void journeeSansClipEstDisponibleEtVide() throws IOException {
        Path empty = Files.writeString(dir.resolve("vide.json"), "{\"date\":\"2026-11-30\"}");

        assertThat(reader.read(empty)).isEqualTo(new TimelineDto(true, List.of()));
    }
}
