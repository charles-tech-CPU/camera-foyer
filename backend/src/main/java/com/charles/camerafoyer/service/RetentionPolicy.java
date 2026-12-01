package com.charles.camerafoyer.service;

import java.time.Clock;
import java.time.LocalDate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Regle de la purge automatique cote serveur, chaque nuit a 00:30 :
 * {@code find /var/lib/motion/jours -name "*.mp4" -mtime +N -delete}, N = app.retention.days.
 *
 * <p>La video du jour J est ecrite a J+1 vers 00:15. "-mtime +N" ne supprime qu'a partir de N+1
 * jours pleins d'anciennete : la video reste donc disponible jusqu'au jour J + N + 1 inclus, et
 * disparait la nuit suivante (ex: N = 7, video du 23/11 visible jusqu'au 01/12).
 */
@Component
public class RetentionPolicy {

    private final int days;
    private final Clock clock;

    public RetentionPolicy(@Value("${app.retention.days}") int days, Clock clock) {
        this.days = days;
        this.clock = clock;
    }

    /** Dernier jour ou la video du jour donne est encore disponible. */
    public LocalDate purgeDate(LocalDate date) {
        return date.plusDays(days + 1L);
    }

    /** Vrai si la purge automatique aurait deja du supprimer la video de ce jour. */
    public boolean isExpired(LocalDate date) {
        return LocalDate.now(clock).isAfter(purgeDate(date));
    }
}
