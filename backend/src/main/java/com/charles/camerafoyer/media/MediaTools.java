package com.charles.camerafoyer.media;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Appels a ffprobe et ffmpeg. Le serveur a un CPU faible : chaque commande passe par "nice"
 * (priorite minimale) quand il est disponible, pour ne pas ralentir les autres applis.
 */
@Component
public class MediaTools {

    private static final Duration PROBE_TIMEOUT = Duration.ofMinutes(1);
    private static final Duration FRAME_TIMEOUT = Duration.ofMinutes(2);

    /** Largeur des vignettes, en pixels (la hauteur suit les proportions de la video). */
    static final int THUMBNAIL_WIDTH = 320;

    private final CommandRunner runner;
    private final String ffmpeg;
    private final String ffprobe;
    private final String nice;

    public MediaTools(
            CommandRunner runner,
            @Value("${app.media.ffmpeg}") String ffmpeg,
            @Value("${app.media.ffprobe}") String ffprobe,
            @Value("${app.media.nice}") String nice) {
        this.runner = runner;
        this.ffmpeg = ffmpeg;
        this.ffprobe = ffprobe;
        this.nice = nice;
    }

    /** Duree de la video, en secondes. */
    public double durationSeconds(Path video) {
        String out = run(
                PROBE_TIMEOUT,
                ffprobe,
                "-v",
                "error",
                "-show_entries",
                "format=duration",
                "-of",
                "default=noprint_wrappers=1:nokey=1",
                video.toString());
        try {
            return Double.parseDouble(out.strip());
        } catch (NumberFormatException ex) {
            throw new MediaException("Duree illisible pour " + video.getFileName() + " : " + out.strip(), ex);
        }
    }

    /** Enregistre en JPEG l'image de la video a l'instant donne, reduite a THUMBNAIL_WIDTH pixels de large. */
    public void extractFrame(Path video, double atSeconds, Path jpeg) {
        run(
                FRAME_TIMEOUT,
                ffmpeg,
                "-nostdin",
                "-v",
                "error",
                "-y",
                // -ss avant -i : saut direct a l'image cle la plus proche, sans decoder le debut
                "-ss",
                String.format(Locale.ROOT, "%.3f", Math.max(0, atSeconds)),
                "-i",
                video.toString(),
                "-frames:v",
                "1",
                "-vf",
                "scale=" + THUMBNAIL_WIDTH + ":-2",
                "-q:v",
                "5",
                jpeg.toString());
    }

    private String run(Duration timeout, String... args) {
        List<String> command = new ArrayList<>();
        if (!nice.isBlank() && Files.isExecutable(Path.of(nice))) {
            command.addAll(List.of(nice, "-n", "19"));
        }
        command.addAll(List.of(args));
        return runner.run(timeout, command);
    }
}
