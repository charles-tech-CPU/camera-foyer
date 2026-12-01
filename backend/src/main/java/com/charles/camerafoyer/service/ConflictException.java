package com.charles.camerafoyer.service;

/** Operation impossible dans l'etat actuel des fichiers (ex: une video gardee existe deja pour ce jour). */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
