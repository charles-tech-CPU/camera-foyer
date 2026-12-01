package com.charles.camerafoyer.web;

import com.charles.camerafoyer.dto.VideoDto;
import com.charles.camerafoyer.service.ThumbnailService;
import com.charles.camerafoyer.service.VideoService;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Liste et suppression des videos, et leurs vignettes. La lecture des fichiers n'est PAS servie
 * ici : nginx les sert directement sous /videos/AAAA-MM-JJ.mp4 (requetes Range pour avancer dans
 * la video).
 */
@RestController
@RequestMapping("/api/videos")
public class VideoController {

    /** Prefixe des vignettes des videos du jour. */
    static final String CATEGORY = "jours";

    private final VideoService videoService;
    private final ThumbnailService thumbnails;

    public VideoController(VideoService videoService, ThumbnailService thumbnails) {
        this.videoService = videoService;
        this.thumbnails = thumbnails;
    }

    @GetMapping
    public List<VideoDto> findAll() {
        List<VideoDto> videos = videoService.findAll();
        // Les videos purgees par le cron des 7 jours laissent une vignette orpheline
        thumbnails.retainOnly(
                CATEGORY, videos.stream().map(v -> key(v.date().toString())).collect(Collectors.toSet()));
        return videos;
    }

    @GetMapping(value = "/{date}/thumbnail", produces = MediaType.IMAGE_JPEG_VALUE)
    public ResponseEntity<Resource> thumbnail(@PathVariable String date) {
        return ThumbnailResponses.of(thumbnails.thumbnail(key(date), videoService.file(date)));
    }

    @DeleteMapping("/{date}")
    public ResponseEntity<Void> delete(@PathVariable String date) {
        videoService.delete(date);
        thumbnails.delete(key(date));
        return ResponseEntity.noContent().build();
    }

    private static String key(String date) {
        return CATEGORY + "-" + date;
    }
}
