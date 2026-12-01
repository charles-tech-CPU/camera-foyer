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
    // Une video 4K de 4 Go peut demander des heures de conversion sur un Pentium
    private static final Duration CONVERSION_TIMEOUT = Duration.ofHours(12);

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

    /** Codec de la premiere piste video (ex: "h264", "hevc"). */
    public String videoCodec(Path video) {
        return run(
                        PROBE_TIMEOUT,
                        ffprobe,
                        "-v",
                        "error",
                        "-select_streams",
                        "v:0",
                        "-show_entries",
                        "stream=codec_name",
                        "-of",
                        "default=noprint_wrappers=1:nokey=1",
                        video.toString())
                .strip();
    }

    /**
     * Ecrit une copie MP4 lisible par tous les navigateurs, avec l'index en tete (lecture
     * immediate). Sans transcode, les pistes sont recopiees telles quelles (quelques secondes).
     * Avec transcode : H.264 + AAC, image limitee a 1920 px de cote (une 4K se decode plus vite
     * qu'elle ne se reencode), un seul coeur pour laisser l'autre aux autres applis.
     */
    public void convertToMp4(Path source, Path target, boolean transcode) {
        List<String> args = new ArrayList<>(List.of(ffmpeg, "-nostdin", "-v", "error", "-y", "-i", source.toString()));
        if (transcode) {
            args.addAll(List.of(
                    "-map",
                    "0:v:0",
                    "-map",
                    "0:a:0?",
                    "-c:v",
                    "libx264",
                    "-preset",
                    "veryfast",
                    "-crf",
                    "23",
                    // 8 bits : les videos HEVC 10 bits (HDR iPhone) ne sont pas lisibles en H.264 10 bits
                    "-pix_fmt",
                    "yuv420p",
                    "-vf",
                    "scale='if(gte(iw,ih),min(1920,iw),-2)':'if(gte(iw,ih),-2,min(1920,ih))'",
                    "-c:a",
                    "aac",
                    "-b:a",
                    "128k",
                    "-threads",
                    "1"));
        } else {
            args.addAll(List.of("-map", "0:v:0", "-map", "0:a:0?", "-c", "copy"));
        }
        args.addAll(List.of("-movflags", "+faststart", "-f", "mp4", target.toString()));
        run(CONVERSION_TIMEOUT, args.toArray(String[]::new));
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
