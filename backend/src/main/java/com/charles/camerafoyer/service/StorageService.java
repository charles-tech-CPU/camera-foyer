package com.charles.camerafoyer.service;

import com.charles.camerafoyer.dto.StorageDto;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Espace occupe par les videos (du jour, gardees, perso) et espace libre du disque. */
@Service
public class StorageService {

    private final Path dailyDir;
    private final Path keptDir;
    private final Path personalDir;

    public StorageService(@Value("${app.videos.dir}") String videosDir, @Value("${app.data.dir}") String dataDir) {
        this.dailyDir = Path.of(videosDir);
        this.keptDir = Path.of(dataDir, "gardees");
        this.personalDir = Path.of(dataDir, "perso");
    }

    public StorageDto storage() {
        long total = 0;
        long free = 0;
        try {
            FileStore store = Files.getFileStore(Files.isDirectory(dailyDir) ? dailyDir : Path.of("."));
            total = store.getTotalSpace();
            free = store.getUsableSpace();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        return new StorageDto(size(dailyDir), size(keptDir), size(personalDir), total, free);
    }

    /** Taille cumulee des fichiers du dossier et de ses sous-dossiers ; 0 s'il n'existe pas. */
    static long size(Path dir) {
        if (!Files.isDirectory(dir)) {
            return 0;
        }
        try (Stream<Path> files = Files.walk(dir)) {
            return files.filter(Files::isRegularFile)
                    .mapToLong(StorageService::sizeOf)
                    .sum();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private static long sizeOf(Path file) {
        try {
            return Files.size(file);
        } catch (IOException ex) {
            // Fichier supprime pendant le parcours (ex: purge automatique)
            return 0;
        }
    }
}
