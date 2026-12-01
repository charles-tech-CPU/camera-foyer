package com.charles.camerafoyer.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.charles.camerafoyer.dto.StorageDto;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StorageServiceTest {

    @TempDir
    Path root;

    @Test
    void additionneLesTaillesParCategorie() throws IOException {
        Path daily = Files.createDirectory(root.resolve("jours"));
        Files.write(daily.resolve("2026-11-30.mp4"), new byte[100]);
        Files.write(daily.resolve("2026-11-29.mp4"), new byte[50]);
        Path kept = Files.createDirectories(root.resolve("data/gardees"));
        Files.write(kept.resolve("2026-10-01.mp4"), new byte[30]);
        Path perso = Files.createDirectories(root.resolve("data/perso/sous-dossier"));
        Files.write(perso.resolve("video.mp4"), new byte[7]);

        StorageDto storage =
                new StorageService(daily.toString(), root.resolve("data").toString()).storage();

        assertThat(storage.dailyBytes()).isEqualTo(150);
        assertThat(storage.keptBytes()).isEqualTo(30);
        assertThat(storage.personalBytes()).isEqualTo(7);
        assertThat(storage.diskTotal()).isPositive();
        assertThat(storage.diskFree()).isPositive().isLessThanOrEqualTo(storage.diskTotal());
    }

    @Test
    void dossiersAbsentsComptentPourZero() {
        StorageDto storage = new StorageService(
                        root.resolve("absent").toString(), root.resolve("data").toString())
                .storage();

        assertThat(storage.dailyBytes()).isZero();
        assertThat(storage.keptBytes()).isZero();
        assertThat(storage.personalBytes()).isZero();
        assertThat(storage.diskTotal()).isPositive();
    }
}
