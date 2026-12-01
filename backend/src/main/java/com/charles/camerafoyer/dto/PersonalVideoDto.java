package com.charles.camerafoyer.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Video personnelle importee a la main (ex: combat de judo filme au telephone). Enregistree dans
 * DATA_DIR/perso/{id}.json, a cote de la video {id}.mp4.
 *
 * @param competition competition qui regroupe plusieurs videos, ou null
 * @param size taille du fichier lisible, 0 tant que la conversion n'est pas finie
 */
public record PersonalVideoDto(
        String id,
        String title,
        @JsonFormat(pattern = "yyyy-MM-dd") LocalDate date,
        String competition,
        Status status,
        long size,
        String originalName,
        Instant uploadedAt) {

    public enum Status {
        /** En attente ou en cours de conversion en MP4 lisible par le navigateur. */
        CONVERTING,
        READY,
        FAILED
    }

    public PersonalVideoDto with(Status newStatus, long newSize) {
        return new PersonalVideoDto(id, title, date, competition, newStatus, newSize, originalName, uploadedAt);
    }
}
