package com.charles.camerafoyer.service;

import com.charles.camerafoyer.dto.TimelineDto;
import com.charles.camerafoyer.dto.TimelineDto.MotionEvent;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Lit la timeline ecrite par serveur/assemble-jour-camera.sh : un clip Motion par entree, dans
 * l'ordre de la video. Les clips consecutifs d'un meme evenement sont regroupes.
 */
@Component
public class TimelineReader {

    private static final Logger LOG = LoggerFactory.getLogger(TimelineReader.class);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final ObjectMapper json;

    public TimelineReader(ObjectMapper json) {
        this.json = json;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record TimelineFile(List<Clip> clips) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Clip(int event, String start, double offset, double duration) {}

    /** Timeline du fichier ; "indisponible" s'il est absent ou illisible (la video reste lisible). */
    public TimelineDto read(Path file) {
        if (!Files.isRegularFile(file)) {
            return TimelineDto.unavailable();
        }
        try {
            TimelineFile timeline = json.readValue(file.toFile(), TimelineFile.class);
            return new TimelineDto(true, group(timeline.clips() == null ? List.of() : timeline.clips()));
        } catch (IOException | DateTimeParseException ex) {
            LOG.warn("Timeline illisible {} : {}", file.getFileName(), ex.getMessage());
            return TimelineDto.unavailable();
        }
    }

    static List<MotionEvent> group(List<Clip> clips) {
        List<MotionEvent> events = new ArrayList<>();
        int i = 0;
        while (i < clips.size()) {
            Clip first = clips.get(i);
            Clip last = first;
            double duration = 0;
            // Clips consecutifs du meme evenement (Motion coupe une detection toutes les minutes)
            while (i < clips.size() && clips.get(i).event() == first.event()) {
                last = clips.get(i);
                duration += last.duration();
                i++;
            }
            LocalTime start = LocalTime.parse(first.start(), TIME);
            LocalTime end = LocalTime.parse(last.start(), TIME).plusNanos((long) (last.duration() * 1e9));
            events.add(new MotionEvent(start.format(TIME), end.format(TIME), first.offset(), duration));
        }
        return events;
    }
}
