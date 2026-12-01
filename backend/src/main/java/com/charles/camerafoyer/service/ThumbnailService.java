package com.charles.camerafoyer.service;

import com.charles.camerafoyer.media.MediaTools;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Vignettes JPEG des videos, creees par ffmpeg a la premiere demande puis gardees en cache dans
 * DATA_DIR/vignettes. Une vignette est refaite si la video est plus recente qu'elle. Une seule
 * generation a la fois : le CPU du serveur est faible.
 */
@Service
public class ThumbnailService {

    /** Cle d'une vignette : "categorie-identifiant" (ex: jours-2026-11-30). Jamais de "/" ni de ".". */
    private static final Pattern KEY = Pattern.compile("[a-z]+-[0-9a-f-]{10,36}");

    private static final String EXTENSION = ".jpg";

    private final Path dir;
    private final MediaTools media;
    private final ReentrantLock lock = new ReentrantLock();

    public ThumbnailService(@Value("${app.data.dir}") String dataDir, MediaTools media) {
        this.dir = Path.of(dataDir, "vignettes").toAbsolutePath().normalize();
        this.media = media;
    }

    /** Vignette de la video (image du milieu), creee si besoin. */
    public Path thumbnail(String key, Path video) {
        Path thumb = file(key);
        if (isFresh(thumb, video)) {
            return thumb;
        }
        lock.lock();
        try {
            // Une autre requete a pu la creer pendant l'attente du verrou
            if (isFresh(thumb, video)) {
                return thumb;
            }
            Files.createDirectories(dir);
            Path tmp = dir.resolve(key + ".tmp" + EXTENSION);
            media.extractFrame(video, media.durationSeconds(video) / 2, tmp);
            Files.move(tmp, thumb, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            return thumb;
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        } finally {
            lock.unlock();
        }
    }

    /** Supprime la vignette d'une video (sans erreur si elle n'existe pas). */
    public void delete(String key) {
        try {
            Files.deleteIfExists(file(key));
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    /**
     * Supprime les vignettes de la categorie dont la video n'existe plus (ex: purgee par le cron
     * des 7 jours). keys contient les cles encore valables.
     */
    public void retainOnly(String category, Set<String> keys) {
        if (!Files.isDirectory(dir)) {
            return;
        }
        String prefix = category + "-";
        try (Stream<Path> files = Files.list(dir)) {
            files.map(path -> path.getFileName().toString())
                    .filter(name -> name.startsWith(prefix) && name.endsWith(EXTENSION))
                    .map(name -> name.substring(0, name.length() - EXTENSION.length()))
                    .filter(key -> KEY.matcher(key).matches() && !keys.contains(key))
                    .forEach(this::delete);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private Path file(String key) {
        if (!KEY.matcher(key).matches()) {
            throw new IllegalArgumentException("Cle de vignette invalide : " + key);
        }
        return dir.resolve(key + EXTENSION);
    }

    private static boolean isFresh(Path thumb, Path video) {
        try {
            return Files.isRegularFile(thumb)
                    && Files.getLastModifiedTime(thumb).compareTo(Files.getLastModifiedTime(video)) >= 0;
        } catch (IOException ex) {
            return false;
        }
    }
}
