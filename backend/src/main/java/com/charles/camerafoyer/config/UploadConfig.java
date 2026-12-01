package com.charles.camerafoyer.config;

import jakarta.servlet.MultipartConfigElement;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.MultipartConfigFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.unit.DataSize;

/**
 * Upload des videos personnelles. Le fichier recu est ecrit au fil de l'eau dans
 * DATA_DIR/perso/.upload (jamais en memoire), sur le meme disque que sa destination : le
 * deplacer ensuite est un simple renommage, meme pour 4 Go.
 */
@Configuration
public class UploadConfig {

    /** Taille maximale d'une video envoyee. */
    public static final DataSize MAX_FILE_SIZE = DataSize.ofGigabytes(4);

    @Bean
    public MultipartConfigElement multipartConfigElement(@Value("${app.data.dir}") String dataDir) {
        Path uploads = Path.of(dataDir, "perso", ".upload");
        try {
            Files.createDirectories(uploads);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        MultipartConfigFactory factory = new MultipartConfigFactory();
        factory.setLocation(uploads.toString());
        factory.setMaxFileSize(MAX_FILE_SIZE);
        // Marge pour les champs texte du formulaire
        factory.setMaxRequestSize(DataSize.ofBytes(
                MAX_FILE_SIZE.toBytes() + DataSize.ofMegabytes(1).toBytes()));
        factory.setFileSizeThreshold(DataSize.ofMegabytes(1));
        return factory.createMultipartConfig();
    }

    /** Une seule conversion a la fois : le CPU du serveur est faible. */
    @Bean(destroyMethod = "shutdownNow")
    public ExecutorService conversionExecutor() {
        return Executors.newSingleThreadExecutor(
                Thread.ofPlatform().name("conversion-video").factory());
    }
}
