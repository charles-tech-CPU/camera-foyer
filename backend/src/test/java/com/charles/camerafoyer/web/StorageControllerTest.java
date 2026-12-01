package com.charles.camerafoyer.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.charles.camerafoyer.service.StorageService;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class StorageControllerTest {

    @TempDir
    Path root;

    @Test
    void renvoieLEspaceDisqueEnJson() throws Exception {
        Path daily = Files.createDirectory(root.resolve("jours"));
        Files.write(daily.resolve("2026-11-30.mp4"), new byte[12]);

        MockMvcBuilders.standaloneSetup(new StorageController(new StorageService(daily.toString(), root.toString())))
                .build()
                .perform(get("/api/storage"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dailyBytes").value(12))
                .andExpect(jsonPath("$.keptBytes").value(0))
                .andExpect(jsonPath("$.diskFree").isNumber());
    }
}
