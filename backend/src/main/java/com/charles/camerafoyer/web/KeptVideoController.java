package com.charles.camerafoyer.web;

import com.charles.camerafoyer.dto.TimelineDto;
import com.charles.camerafoyer.dto.VideoDto;
import com.charles.camerafoyer.service.KeptVideoService;
import com.charles.camerafoyer.service.ThumbnailService;
import com.charles.camerafoyer.service.TimelineReader;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Videos gardees (exemptees de la purge des 7 jours), servies par nginx sous /gardees/AAAA-MM-JJ.mp4. */
@RestController
@RequestMapping("/api/kept")
public class KeptVideoController {

    static final String CATEGORY = "gardees";

    private final KeptVideoService kept;
    private final ThumbnailService thumbnails;
    private final TimelineReader timelines;

    public KeptVideoController(KeptVideoService kept, ThumbnailService thumbnails, TimelineReader timelines) {
        this.kept = kept;
        this.thumbnails = thumbnails;
        this.timelines = timelines;
    }

    @GetMapping
    public List<VideoDto> findAll() {
        List<VideoDto> videos = kept.findAll();
        thumbnails.retainOnly(
                CATEGORY, videos.stream().map(v -> key(v.date().toString())).collect(Collectors.toSet()));
        return videos;
    }

    @GetMapping(value = "/{date}/thumbnail", produces = MediaType.IMAGE_JPEG_VALUE)
    public ResponseEntity<Resource> thumbnail(@PathVariable String date) {
        return ThumbnailResponses.of(thumbnails.thumbnail(key(date), kept.file(date)));
    }

    @GetMapping("/{date}/timeline")
    public TimelineDto timeline(@PathVariable String date) {
        return timelines.read(kept.timeline(date));
    }

    /** Ne plus garder : { "deleted": true } si la video, trop ancienne, a ete supprimee directement. */
    @PostMapping("/{date}/unkeep")
    public Map<String, Boolean> unkeep(@PathVariable String date) {
        boolean deleted = kept.unkeep(date);
        thumbnails.delete(key(date));
        return Map.of("deleted", deleted);
    }

    @DeleteMapping("/{date}")
    public ResponseEntity<Void> delete(@PathVariable String date) {
        kept.delete(date);
        thumbnails.delete(key(date));
        return ResponseEntity.noContent().build();
    }

    private static String key(String date) {
        return CATEGORY + "-" + date;
    }
}
