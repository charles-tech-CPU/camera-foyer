package com.charles.camerafoyer.web;

import com.charles.camerafoyer.dto.StorageDto;
import com.charles.camerafoyer.service.StorageService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class StorageController {

    private final StorageService storage;

    public StorageController(StorageService storage) {
        this.storage = storage;
    }

    @GetMapping("/api/storage")
    public StorageDto storage() {
        return storage.storage();
    }
}
