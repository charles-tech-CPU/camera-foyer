package com.charles.camerafoyer.dto;

import java.util.List;

/**
 * Moments de mouvement d'une journee, d'apres le fichier AAAA-MM-JJ.json ecrit par le script
 * d'assemblage de nuit.
 *
 * @param available faux si la journee n'a pas de timeline (video assemblee avant son installation)
 */
public record TimelineDto(boolean available, List<MotionEvent> events) {

    public static TimelineDto unavailable() {
        return new TimelineDto(false, List.of());
    }

    /**
     * Un evenement Motion (une detection, qui peut couvrir plusieurs clips d'une minute).
     *
     * @param start heure de debut, HH:MM:SS
     * @param end heure de fin, HH:MM:SS
     * @param offset position du debut dans la video du jour, en secondes
     * @param duration duree dans la video, en secondes
     */
    public record MotionEvent(String start, String end, double offset, double duration) {}
}
