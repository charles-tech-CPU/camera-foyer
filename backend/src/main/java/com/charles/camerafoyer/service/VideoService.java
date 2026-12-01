package com.charles.camerafoyer.service;

import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Videos journalieres de la camera : un fichier AAAA-MM-JJ.mp4 par jour dans le dossier
 * app.videos.dir (variable VIDEOS_DIR), purge automatiquement par le cron des 7 jours.
 */
@Service
public class VideoService extends DateVideoFolder {

    public VideoService(@Value("${app.videos.dir}") String videosDir) {
        super(Path.of(videosDir));
    }
}
