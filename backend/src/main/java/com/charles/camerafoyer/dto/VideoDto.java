package com.charles.camerafoyer.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.LocalDate;

/**
 * Video d'une journee : sa date (tiree du nom AAAA-MM-JJ.mp4), sa taille en octets et, pour une
 * video soumise a la purge automatique, le dernier jour ou elle sera encore la (absent pour une
 * video gardee).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record VideoDto(
        @JsonFormat(pattern = "yyyy-MM-dd") LocalDate date,
        long size,
        @JsonFormat(pattern = "yyyy-MM-dd") LocalDate purgeDate) {

    public VideoDto(LocalDate date, long size) {
        this(date, size, null);
    }

    public VideoDto withPurgeDate(LocalDate purgeDate) {
        return new VideoDto(date, size, purgeDate);
    }
}
