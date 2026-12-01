package com.charles.camerafoyer.service;

import com.charles.camerafoyer.dto.VideoDto;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Videos gardees : deplacees du dossier des videos du jour vers DATA_DIR/gardees, que la purge
 * automatique ne parcourt pas. Elles ne sont donc jamais supprimees par le cron, meme s'il change.
 */
@Service
public class KeptVideoService {

    private final VideoService daily;
    private final DateVideoFolder kept;
    private final RetentionPolicy retention;

    public KeptVideoService(VideoService daily, @Value("${app.data.dir}") String dataDir, RetentionPolicy retention) {
        this.daily = daily;
        this.kept = new DateVideoFolder(Path.of(dataDir, "gardees"));
        this.retention = retention;
    }

    public List<VideoDto> findAll() {
        return kept.findAll();
    }

    public Path file(String date) {
        return kept.file(date);
    }

    /** Garde la video du jour donne : elle quitte le dossier purge par le cron. */
    public VideoDto keep(String date) {
        Path source = daily.file(date);
        Path target = kept.resolve(date);
        if (Files.exists(target)) {
            throw new ConflictException("La video du " + date + " est deja gardee");
        }
        move(source, target);
        moveTimeline(daily.timeline(date), kept.timeline(date));
        return new VideoDto(DateVideoFolder.parseDate(date), size(target));
    }

    /**
     * Ne garde plus la video : elle retourne dans le dossier des videos du jour, ou est supprimee
     * tout de suite si la purge automatique l'aurait deja effacee.
     *
     * @return vrai si la video a ete supprimee
     */
    public boolean unkeep(String date) {
        Path source = kept.file(date);
        if (retention.isExpired(DateVideoFolder.parseDate(date))) {
            kept.delete(date);
            return true;
        }
        Path target = daily.resolve(date);
        if (Files.exists(target)) {
            throw new ConflictException("Une video du " + date + " existe deja dans les videos du jour");
        }
        move(source, target);
        moveTimeline(kept.timeline(date), daily.timeline(date));
        return false;
    }

    public void delete(String date) {
        kept.delete(date);
    }

    /**
     * Deplace en deux temps : vers un fichier .part du dossier cible (renommage instantane sur le
     * meme disque, copie sinon), puis renommage atomique. Une video a moitie copiee ne porte donc
     * jamais le nom final, et en cas de coupure elle reste dans le dossier cible.
     */
    private static void move(Path source, Path target) {
        try {
            Files.createDirectories(target.getParent());
            Path part = target.resolveSibling(target.getFileName() + ".part");
            Files.move(source, part, StandardCopyOption.REPLACE_EXISTING);
            Files.move(part, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    /** La timeline suit sa video ; une journee sans timeline n'est pas une erreur. */
    private static void moveTimeline(Path source, Path target) {
        if (Files.isRegularFile(source)) {
            move(source, target);
        }
    }

    public Path timeline(String date) {
        kept.file(date);
        return kept.timeline(date);
    }

    private static long size(Path file) {
        try {
            return Files.size(file);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
