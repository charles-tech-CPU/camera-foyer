package com.charles.camerafoyer.service;

import com.charles.camerafoyer.dto.PersonalVideoDto;
import com.charles.camerafoyer.dto.PersonalVideoDto.Status;
import com.charles.camerafoyer.media.MediaException;
import com.charles.camerafoyer.media.MediaTools;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Videos personnelles, dans DATA_DIR/perso : jamais touchees par la purge automatique. Par video
 * : {id}.json (titre, date, competition, etat), {id}.mp4 (fichier lisible) et, pendant la
 * conversion, {id}.source.{ext} (fichier envoye).
 *
 * <p>La conversion tourne en arriere-plan, une seule a la fois : l'upload repond tout de suite et
 * les autres requetes ne sont jamais bloquees. Les videos HEVC (iPhone) sont reencodees en H.264,
 * les autres sont seulement remises au format MP4.
 */
@Service
public class PersonalVideoService {

    private static final Logger LOG = LoggerFactory.getLogger(PersonalVideoService.class);

    public static final Set<String> EXTENSIONS = Set.of("mp4", "mov", "m4v");
    static final int MAX_TEXT_LENGTH = 120;

    private static final Pattern ID = Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    private static final String META = ".json";
    private static final String VIDEO = ".mp4";
    private static final String SOURCE = ".source.";

    private final Path dir;
    private final MediaTools media;
    private final ExecutorService conversions;
    private final ObjectMapper json;
    private final Clock clock;

    public PersonalVideoService(
            @Value("${app.data.dir}") String dataDir,
            MediaTools media,
            @Qualifier("conversionExecutor") ExecutorService conversions,
            ObjectMapper json,
            Clock clock) {
        this.dir = Path.of(dataDir, "perso").toAbsolutePath().normalize();
        this.media = media;
        this.conversions = conversions;
        this.json = json;
        this.clock = clock;
    }

    /** Videos de la plus recente a la plus ancienne (puis par titre). */
    public List<PersonalVideoDto> findAll() {
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(dir)) {
            return files.filter(path -> isMetaName(path.getFileName().toString()))
                    .map(this::readQuietly)
                    .filter(Objects::nonNull)
                    .sorted(Comparator.comparing(PersonalVideoDto::date)
                            .reversed()
                            .thenComparing(PersonalVideoDto::title, String.CASE_INSENSITIVE_ORDER))
                    .toList();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    /** Enregistre la video envoyee et lance sa conversion en arriere-plan. */
    public PersonalVideoDto upload(MultipartFile file, String title, String date, String competition) {
        String extension = extension(file.getOriginalFilename());
        PersonalVideoDto video = new PersonalVideoDto(
                UUID.randomUUID().toString(),
                text(title, "Le titre"),
                parseDate(date),
                optionalText(competition),
                Status.CONVERTING,
                0,
                file.getOriginalFilename(),
                Instant.now(clock));
        try {
            Files.createDirectories(dir);
            // transferTo(File) : simple renommage du fichier temporaire de Tomcat (meme disque)
            file.transferTo(dir.resolve(video.id() + SOURCE + extension).toFile());
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        write(video);
        conversions.execute(() -> convert(video.id()));
        return video;
    }

    /** Fichier lisible d'une video prete. */
    public Path file(String id) {
        PersonalVideoDto video = find(id);
        Path file = dir.resolve(video.id() + VIDEO);
        if (video.status() != Status.READY || !Files.isRegularFile(file)) {
            throw new VideoNotFoundException(id);
        }
        return file;
    }

    /** Supprime la video et tous ses fichiers. */
    public void delete(String id) {
        PersonalVideoDto video = find(id);
        try (Stream<Path> files = Files.list(dir)) {
            files.filter(path -> path.getFileName().toString().startsWith(video.id() + "."))
                    .sorted(Comparator.comparing((Path path) -> path.toString().endsWith(META)))
                    .forEach(PersonalVideoService::deleteQuietly);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    /** Au demarrage : reprend les conversions interrompues (redemarrage du serveur). */
    @EventListener(ApplicationReadyEvent.class)
    public void resumeConversions() {
        findAll().stream()
                .filter(video -> video.status() == Status.CONVERTING)
                .forEach(video -> conversions.execute(() -> convert(video.id())));
    }

    /** Convertit la source en MP4 lisible par le navigateur, puis met a jour l'etat. */
    void convert(String id) {
        PersonalVideoDto video = readQuietly(dir.resolve(id + META));
        Path source = source(id);
        if (video == null || video.status() != Status.CONVERTING || source == null) {
            return;
        }
        Path target = dir.resolve(id + VIDEO);
        Path part = dir.resolve(id + ".part");
        try {
            boolean transcode = !"h264".equals(media.videoCodec(source));
            LOG.info("Conversion de {} ({}) : {}", id, source.getFileName(), transcode ? "H.264" : "copie MP4");
            media.convertToMp4(source, part, transcode);
            Files.move(part, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            Files.delete(source);
            write(video.with(Status.READY, Files.size(target)));
        } catch (MediaException | IOException ex) {
            LOG.warn("Conversion de {} en echec : {}", id, ex.getMessage());
            deleteQuietly(part);
            // Video supprimee pendant la conversion : rien a mettre a jour
            if (Files.exists(dir.resolve(id + META))) {
                write(video.with(Status.FAILED, 0));
            }
        }
    }

    private PersonalVideoDto find(String id) {
        if (id == null || !ID.matcher(id).matches()) {
            throw new IllegalArgumentException("Identifiant de video invalide : " + id);
        }
        PersonalVideoDto video = readQuietly(dir.resolve(id + META));
        if (video == null) {
            throw new VideoNotFoundException(id);
        }
        return video;
    }

    private static boolean isMetaName(String name) {
        return name.endsWith(META)
                && ID.matcher(name.substring(0, name.length() - META.length())).matches();
    }

    private Path source(String id) {
        return EXTENSIONS.stream()
                .map(ext -> dir.resolve(id + SOURCE + ext))
                .filter(Files::isRegularFile)
                .findFirst()
                .orElse(null);
    }

    private PersonalVideoDto readQuietly(Path meta) {
        if (!Files.isRegularFile(meta)) {
            return null;
        }
        try {
            PersonalVideoDto video = json.readValue(meta.toFile(), PersonalVideoDto.class);
            // Fiche incomplete ou qui ne correspond pas a son nom de fichier : ignoree
            boolean valid = video != null
                    && meta.getFileName().toString().equals(video.id() + META)
                    && video.title() != null
                    && video.date() != null
                    && video.status() != null;
            return valid ? video : null;
        } catch (IOException ex) {
            LOG.warn("Fiche de video illisible : {}", meta.getFileName());
            return null;
        }
    }

    /** Ecriture atomique de la fiche : jamais de JSON a moitie ecrit. */
    private void write(PersonalVideoDto video) {
        try {
            Path tmp = dir.resolve(video.id() + ".json.tmp");
            json.writeValue(tmp.toFile(), video);
            Files.move(
                    tmp,
                    dir.resolve(video.id() + META),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private static String extension(String filename) {
        String name = filename == null ? "" : filename;
        int dot = name.lastIndexOf('.');
        String extension = dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
        if (!EXTENSIONS.contains(extension)) {
            throw new IllegalArgumentException("Format non accepte (.mp4, .mov ou .m4v) : " + name);
        }
        return extension;
    }

    private static String text(String value, String label) {
        String text = optionalText(value);
        if (text == null) {
            throw new IllegalArgumentException(label + " est obligatoire");
        }
        return text;
    }

    private static String optionalText(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String text = value.strip();
        if (text.length() > MAX_TEXT_LENGTH) {
            throw new IllegalArgumentException("Texte trop long (" + MAX_TEXT_LENGTH + " caracteres maximum)");
        }
        return text;
    }

    private static LocalDate parseDate(String value) {
        LocalDate date = DateVideoFolder.parseDate(value);
        if (date == null) {
            throw new IllegalArgumentException("Date invalide, format attendu AAAA-MM-JJ : " + value);
        }
        return date;
    }

    private static void deleteQuietly(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException ex) {
            LOG.warn("Suppression impossible de {} : {}", file.getFileName(), ex.getMessage());
        }
    }
}
