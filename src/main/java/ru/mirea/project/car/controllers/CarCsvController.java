package ru.mirea.project.car.controllers;

import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import ru.mirea.project.car.enums.CarImportMode;
import ru.mirea.project.car.services.CarCsvService;

import java.util.Map;

@RestController
@RequestMapping("/api/cars")
@RequiredArgsConstructor
public class CarCsvController {

    private final CarCsvService carCsvService;

    @PostMapping(
            value = "/import/validate",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public Map<String, Object> validateImport(
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "CREATE_ONLY") CarImportMode mode
    ) {
        return carCsvService.validateCars(file, mode);
    }

    @PostMapping(
            value = "/import",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public Map<String, Integer> importCars(
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "CREATE_ONLY") CarImportMode mode
    ) {
        int count = carCsvService.importCars(file, mode);

        return Map.of("imported", count);
    }
}