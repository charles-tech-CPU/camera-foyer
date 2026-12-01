package com.charles.camerafoyer.web;

import com.charles.camerafoyer.dto.PersonalVideoDto;
import com.charles.camerafoyer.service.PersonalVideoService;
import com.charles.camerafoyer.service.ThumbnailService;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Videos personnelles importees a la main, servies par nginx sous /perso/{id}.mp4. */
@RestController
@RequestMapping("/api/personal")
public class PersonalVideoController {

    static final String CATEGORY = "perso";

    private final PersonalVideoService videos;
    private final ThumbnailService thumbnails;

    public PersonalVideoController(PersonalVideoService videos, ThumbnailService thumbnails) {
        this.videos = videos;
        this.thumbnails = thumbnails;
    }

    @GetMapping
    public List<PersonalVideoDto> findAll() {
        List<PersonalVideoDto> all = videos.findAll();
        thumbnails.retainOnly(CATEGORY, all.stream().map(v -> key(v.id())).collect(Collectors.toSet()));
        return all;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<PersonalVideoDto> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam("title") String title,
            @RequestParam("date") String date,
            @RequestParam(value = "competition", required = false) String competition) {
        return ResponseEntity.status(HttpStatus.CREATED).body(videos.upload(file, title, date, competition));
    }

    @GetMapping(value = "/{id}/thumbnail", produces = MediaType.IMAGE_JPEG_VALUE)
    public ResponseEntity<Resource> thumbnail(@PathVariable String id) {
        return ThumbnailResponses.of(thumbnails.thumbnail(key(id), videos.file(id)));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable String id) {
        videos.delete(id);
        thumbnails.delete(key(id));
        return ResponseEntity.noContent().build();
    }

    private static String key(String id) {
        return CATEGORY + "-" + id;
    }
}
