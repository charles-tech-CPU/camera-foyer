package com.charles.camerafoyer.web;

import java.nio.file.Path;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/** Reponse HTTP d'une vignette JPEG. */
final class ThumbnailResponses {

    private ThumbnailResponses() {}

    static ResponseEntity<Resource> of(Path jpeg) {
        // no-cache : le navigateur revalide, une video supprimee puis recreee change de vignette
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noCache())
                .contentType(MediaType.IMAGE_JPEG)
                .body(new FileSystemResource(jpeg));
    }
}
