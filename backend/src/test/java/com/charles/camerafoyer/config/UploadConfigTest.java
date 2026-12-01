package com.charles.camerafoyer.config;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.MultipartConfigElement;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class UploadConfigTest {

    @TempDir
    Path data;

    @Test
    void lesUploadsSontEcritsSurLeDisqueDesVideosPerso() {
        MultipartConfigElement config = new UploadConfig().multipartConfigElement(data.toString());

        assertThat(data.resolve("perso/.upload")).isDirectory();
        assertThat(config.getLocation()).isEqualTo(data.resolve("perso/.upload").toString());
        assertThat(config.getMaxFileSize()).isEqualTo(4L * 1024 * 1024 * 1024);
        assertThat(config.getMaxRequestSize()).isGreaterThan(config.getMaxFileSize());
    }

    @Test
    void uneSeuleConversionALaFois() throws Exception {
        ExecutorService executor = new UploadConfig().conversionExecutor();
        try {
            assertThat(executor.submit(() -> Thread.currentThread().getName()).get())
                    .isEqualTo("conversion-video");
        } finally {
            executor.shutdownNow();
        }
    }
}
