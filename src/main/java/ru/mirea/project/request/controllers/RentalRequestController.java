package ru.mirea.project.request.controllers;

import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import ru.mirea.project.request.dto.RentalRequestCreateRequestDTO;
import ru.mirea.project.request.dto.RentalRequestDTO;
import ru.mirea.project.request.dto.RentalRequestUpdateRequestDTO;
import ru.mirea.project.request.enums.Priority;
import ru.mirea.project.request.enums.RequestStatus;
import ru.mirea.project.request.services.RentalRequestService;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/requests")
public class RentalRequestController {

    private final RentalRequesчtService rentalRequestService;

    public RentalRequestController(RentalRequestService rentalRequestService) {
        this.rentalRequestService = rentalRequestService;
    }

    @GetMapping
    public Page<RentalRequestDTO> getAll(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "createdAt,desc") String sort,
            @RequestParam(required = false) RequestStatus status,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "false") boolean archived) {
        return rentalRequestService.findAll(page, size, sort, status, search, archived);
    }

    @GetMapping("/search")
    public Page<RentalRequestDTO> search(
            @RequestParam(required = false) RequestStatus status,
            @RequestParam(required = false) Priority priority,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "false") boolean archived,
            @RequestParam(defaultValue = "createdAt,desc") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return rentalRequestService.search(status, priority, from, to, search, archived, sort, page, size);
    }

    @GetMapping(value = "/export", produces = "text/csv")
    public ResponseEntity<byte[]> export(
            @RequestParam(required = false) RequestStatus status,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "false") boolean archived) {
        byte[] csv = rentalRequestService.export(status, search, archived);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"requests.csv\"")
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(csv);
    }

    @GetMapping("/analytics")
    public Map<RequestStatus, Long> analytics() {
        return rentalRequestService.getStatistics();
    }

    @GetMapping("/{id}")
    public RentalRequestDTO getById(@PathVariable UUID id) {
        return rentalRequestService.findById(id);
    }

    @PostMapping
    public RentalRequestDTO create(@Valid @RequestBody RentalRequestCreateRequestDTO dto) {
        return rentalRequestService.create(dto);
    }

    @PutMapping("/{id}")
    public RentalRequestDTO update(
            @PathVariable UUID id,
            @Valid @RequestBody RentalRequestUpdateRequestDTO dto) {
        return rentalRequestService.update(id, dto);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> archive(@PathVariable UUID id) {
        rentalRequestService.archive(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/restore")
    public ResponseEntity<Void> restore(@PathVariable UUID id) {
        rentalRequestService.restore(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/bulk")
    public ResponseEntity<Void> bulk(@RequestBody Map<String, Object> body) {
        rentalRequestService.bulkAction(idsFrom(body), (String) body.get("action"));
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/bulk/status")
    public Map<String, Integer> bulkStatus(@RequestBody Map<String, Object> body) {
        Object rawStatus = body.get("status");
        if (rawStatus == null) {
            throw new IllegalArgumentException("Укажите статус");
        }
        RequestStatus status = RequestStatus.valueOf(rawStatus.toString());
        int updated = rentalRequestService.bulkStatus(idsFrom(body), status);
        return Map.of("updated", updated);
    }

    @PostMapping(value = "/import/validate", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, Object> validateCsv(@RequestParam("file") MultipartFile file) {
        return rentalRequestService.validateCsv(file);
    }

    @PostMapping(value = "/import/csv", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, Integer>> importCsv(@RequestParam("file") MultipartFile file) {
        int created = rentalRequestService.importFromCsv(file);
        return ResponseEntity.ok(Map.of("created", created));
    }

    private List<UUID> idsFrom(Map<String, Object> body) {
        Object raw = body.get("ids");
        if (!(raw instanceof List<?> list) || list.isEmpty()) {
            throw new IllegalArgumentException("Укажите заявки");
        }
        return list.stream()
                .map(value -> UUID.fromString(String.valueOf(value)))
                .toList();
    }
}
