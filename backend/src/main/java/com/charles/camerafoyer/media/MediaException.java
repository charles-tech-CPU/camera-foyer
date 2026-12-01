package com.charles.camerafoyer.media;

/** Echec d'un outil externe (ffmpeg, ffprobe) : code de retour non nul, delai depasse, sortie illisible. */
public class MediaException extends RuntimeException {

    public MediaException(String message) {
        super(message);
    }

    public MediaException(String message, Throwable cause) {
        super(message, cause);
    }
}
