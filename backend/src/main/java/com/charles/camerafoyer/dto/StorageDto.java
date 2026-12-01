package com.charles.camerafoyer.dto;

/**
 * Espace disque, en octets : occupe par chaque categorie de videos, puis taille totale et espace
 * libre du disque qui porte les videos du jour.
 */
public record StorageDto(long dailyBytes, long keptBytes, long personalBytes, long diskTotal, long diskFree) {}
