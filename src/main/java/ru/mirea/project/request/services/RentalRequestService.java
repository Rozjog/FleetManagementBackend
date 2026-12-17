package ru.mirea.project.request.services;

import jakarta.persistence.criteria.Predicate;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.CSVRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import ru.mirea.project.request.dto.RentalRequestCreateRequestDTO;
import ru.mirea.project.request.dto.RentalRequestDTO;
import ru.mirea.project.request.dto.RentalRequestUpdateRequestDTO;
import ru.mirea.project.request.enums.Priority;
import ru.mirea.project.request.enums.RequestStatus;
import ru.mirea.project.request.models.RentalRequest;
import ru.mirea.project.request.repositories.RentalRequestRepository;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class RentalRequestService {

    private static final Set<String> SORT_FIELDS = Set.of(
            "createdAt", "startDate", "endDate", "monthlyPrice", "status", "priority", "externalId"
    );

    private final RentalRequestRepository repository;

    public RentalRequestService(RentalRequestRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public Page<RentalRequestDTO> findAll(int page, int size, String sort,
                                          RequestStatus status, String search, boolean archived) {
        return search(status, null, null, null, search, archived, sort, page, size);
    }

    @Transactional(readOnly = true)
    public Page<RentalRequestDTO> search(RequestStatus status, Priority priority,
                                         LocalDate from, LocalDate to, String search,
                                         boolean archived, String sort, int page, int size) {
        return repository.findAll(
                filterSpec(status, priority, from, to, archived, blankToNull(search)),
                pageOf(page, size, sort)
        ).map(this::toDto);
    }

    @Transactional(readOnly = true)
    public byte[] export(RequestStatus status, String search, boolean archived) {
        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setHeader("externalId", "userId", "carId", "startDate", "endDate",
                        "monthlyPrice", "notes", "status", "priority", "id", "archived")
                .get();
        StringWriter writer = new StringWriter();
        try (CSVPrinter printer = new CSVPrinter(writer, format)) {
            int page = 0;
            Page<RentalRequest> result;
            do {
                result = repository.findAll(
                        filterSpec(status, null, null, null, archived, blankToNull(search)),
                        pageOf(page, 200, "createdAt,desc")
                );
                for (RentalRequest request : result.getContent()) {
                    printer.printRecord(
                            request.getExternalId(),
                            request.getUserId(),
                            request.getCarId(),
                            request.getStartDate(),
                            request.getEndDate(),
                            request.getMonthlyPrice(),
                            request.getNotes(),
                            request.getStatus(),
                            request.getPriority(),
                            request.getId(),
                            request.getArchived()
                    );
                }
                page++;
            } while (result.hasNext());
        } catch (IOException e) {
            throw new IllegalStateException("Ошибка формирования CSV-файла", e);
        }
        return ("\uFEFF" + writer).getBytes(StandardCharsets.UTF_8);
    }

    private Specification<RentalRequest> filterSpec(
            RequestStatus status, Priority priority,
            LocalDate from, LocalDate to,
            boolean archived, String search) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("archived"), archived));
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (priority != null) {
                predicates.add(cb.equal(root.get("priority"), priority));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("startDate"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("endDate"), to));
            }
            if (search != null) {
                String pattern = "%" + search.toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("externalId")), pattern),
                        cb.like(cb.lower(root.get("notes")), pattern)
                ));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    @Transactional(readOnly = true)
    public RentalRequestDTO findById(UUID id) {
        return repository.findById(id)
                .map(this::toDto)
                .orElseThrow(() -> new NoSuchElementException("Заявка не найдена: " + id));
    }

    @Transactional
    public RentalRequestDTO create(RentalRequestCreateRequestDTO dto) {
        validatePeriod(dto.getStartDate(), dto.getEndDate());

        if (dto.getExternalId() != null && repository.existsByExternalId(dto.getExternalId())) {
            throw new IllegalArgumentException("Заявка с таким внешним идентификатором уже существует");
        }

        RentalRequest entity = new RentalRequest();
        entity.setExternalId(dto.getExternalId());
        entity.setCarId(dto.getCarId());
        entity.setUserId(dto.getUserId());
        entity.setStartDate(dto.getStartDate());
        entity.setEndDate(dto.getEndDate());
        entity.setMonthlyPrice(dto.getMonthlyPrice());
        entity.setStatus(RequestStatus.NEW);
        entity.setPriority(dto.getPriority() != null ? dto.getPriority() : Priority.NORMAL);
        entity.setIsLongTerm(true);
        entity.setArchived(false);
        entity.setNotes(dto.getNotes());
        entity.setCreatedAt(OffsetDateTime.now());
        entity.setUpdatedAt(OffsetDateTime.now());

        return toDto(repository.save(entity));
    }

    @Transactional
    public RentalRequestDTO update(UUID id, RentalRequestUpdateRequestDTO dto) {
        RentalRequest entity = repository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Заявка не найдена"));

        if (dto.getVersion() != null && !dto.getVersion().equals(entity.getVersion())) {
            throw new IllegalArgumentException("Конфликт версий. Данные были изменены другим пользователем");
        }

        if (dto.getStartDate() != null) entity.setStartDate(dto.getStartDate());
        if (dto.getEndDate() != null) entity.setEndDate(dto.getEndDate());
        if (dto.getMonthlyPrice() != null) entity.setMonthlyPrice(dto.getMonthlyPrice());
        if (dto.getStatus() != null) entity.setStatus(dto.getStatus());
        if (dto.getPriority() != null) entity.setPriority(dto.getPriority());
        if (dto.getNotes() != null) entity.setNotes(dto.getNotes());

        validatePeriod(entity.getStartDate(), entity.getEndDate());
        entity.setUpdatedAt(OffsetDateTime.now());

        return toDto(repository.save(entity));
    }

    @Transactional
    public void archive(UUID id) {
        RentalRequest entity = repository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Заявка не найдена"));
        entity.setArchived(true);
        entity.setArchivedAt(OffsetDateTime.now());
        repository.save(entity);
    }

    @Transactional
    public void restore(UUID id) {
        RentalRequest entity = repository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Заявка не найдена"));
        entity.setArchived(false);
        entity.setArchivedAt(null);
        repository.save(entity);
    }

    @Transactional
    public void bulkAction(List<UUID> ids, String action) {
        for (UUID id : ids) {
            if ("ARCHIVE".equalsIgnoreCase(action)) {
                archive(id);
            } else if ("RESTORE".equalsIgnoreCase(action)) {
                restore(id);
            } else {
                throw new IllegalArgumentException("Действие должно быть ARCHIVE или RESTORE");
            }
        }
    }

    @Transactional
    public int bulkStatus(List<UUID> ids, RequestStatus status) {
        int updated = 0;
        for (UUID id : ids) {
            RentalRequest entity = repository.findById(id)
                    .orElseThrow(() -> new NoSuchElementException("Заявка не найдена: " + id));
            entity.setStatus(status);
            entity.setUpdatedAt(OffsetDateTime.now());
            repository.save(entity);
            updated++;
        }
        return updated;
    }

    @Transactional(readOnly = true)
    public Map<RequestStatus, Long> getStatistics() {
        return java.util.Arrays.stream(RequestStatus.values())
                .collect(Collectors.toMap(
                        status -> status,
                        repository::countByStatusAndArchivedFalse
                ));
    }

    @Transactional(readOnly = true)
    public Map<String, Object> validateCsv(MultipartFile file) {
        List<String> errors = new ArrayList<>();
        List<CSVRecord> records = readRecords(file, errors);
        Set<String> seenExternalIds = new HashSet<>();
        int rowNumber = 1;
        for (CSVRecord record : records) {
            rowNumber++;
            validateRecord(record, rowNumber, errors, seenExternalIds, true);
        }
        return Map.of(
                "valid", errors.isEmpty(),
                "rows", records.size(),
                "errors", errors
        );
    }

    @Transactional
    public int importFromCsv(MultipartFile file) {
        List<String> errors = new ArrayList<>();
        List<CSVRecord> records = readRecords(file, errors);
        if (!errors.isEmpty()) {
            throw new IllegalArgumentException(String.join("; ", errors));
        }
        if (records.isEmpty()) {
            throw new IllegalArgumentException("В файле нет строк для импорта");
        }
        Set<String> seenExternalIds = new HashSet<>();
        int count = 0;
        int rowNumber = 1;
        for (CSVRecord record : records) {
            rowNumber++;
            int before = errors.size();
            validateRecord(record, rowNumber, errors, seenExternalIds, true);
            if (errors.size() > before) {
                throw new IllegalArgumentException(errors.get(errors.size() - 1));
            }
            RentalRequest request = new RentalRequest();
            request.setExternalId(emptyToNull(record.get(0)));
            request.setUserId(Long.parseLong(record.get(1).trim()));
            request.setCarId(Long.parseLong(record.get(2).trim()));
            request.setStartDate(LocalDate.parse(record.get(3).trim()));
            request.setEndDate(LocalDate.parse(record.get(4).trim()));
            request.setMonthlyPrice(Integer.parseInt(record.get(5).trim()));
            request.setNotes(record.size() > 6 ? emptyToNull(record.get(6)) : null);
            request.setStatus(RequestStatus.NEW);
            request.setPriority(Priority.NORMAL);
            request.setCreatedAt(OffsetDateTime.now());
            request.setUpdatedAt(OffsetDateTime.now());
            request.setArchived(false);
            request.setIsLongTerm(true);
            repository.save(request);
            count++;
        }
        return count;
    }

    private void validatePeriod(LocalDate start, LocalDate end) {
        if (end == null || start == null || !end.isAfter(start.plusDays(29))) {
            throw new IllegalArgumentException("Минимальный срок аренды — 30 дней");
        }
    }

    private void validateRecord(CSVRecord record, int rowNumber, List<String> errors,
                                Set<String> seenExternalIds, boolean checkDatabase) {
        if (record.size() < 6) {
            errors.add("Строка " + rowNumber + ": нужно минимум 6 колонок");
            return;
        }
        try {
            Long.parseLong(record.get(1).trim());
            Long.parseLong(record.get(2).trim());
        } catch (NumberFormatException e) {
            errors.add("Строка " + rowNumber + ": userId и carId должны быть числами");
            return;
        }
        LocalDate start;
        LocalDate end;
        try {
            start = LocalDate.parse(record.get(3).trim());
            end = LocalDate.parse(record.get(4).trim());
        } catch (DateTimeParseException e) {
            errors.add("Строка " + rowNumber + ": дата должна быть в формате ГГГГ-ММ-ДД");
            return;
        }
        int price;
        try {
            price = Integer.parseInt(record.get(5).trim());
        } catch (NumberFormatException e) {
            errors.add("Строка " + rowNumber + ": цена должна быть целым числом");
            return;
        }
        if (price <= 0) {
            errors.add("Строка " + rowNumber + ": цена должна быть больше нуля");
        }
        if (!end.isAfter(start.plusDays(29))) {
            errors.add("Строка " + rowNumber + ": минимальный срок аренды — 30 дней");
        }
        String externalId = emptyToNull(record.get(0));
        if (externalId != null) {
            if (!seenExternalIds.add(externalId)) {
                errors.add("Строка " + rowNumber + ": externalId повторяется в файле");
            } else if (checkDatabase && repository.existsByExternalId(externalId)) {
                errors.add("Строка " + rowNumber + ": заявка с таким externalId уже есть");
            }
        }
    }

    private List<CSVRecord> readRecords(MultipartFile file, List<String> errors) {
        if (file == null || file.isEmpty()) {
            errors.add("Файл пустой");
            return List.of();
        }
        try {
            CSVFormat format = CSVFormat.DEFAULT.builder()
                    .setTrim(true)
                    .setIgnoreEmptyLines(true)
                    .get();
            try (CSVParser parser = CSVParser.parse(
                    new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8), format)) {
                List<CSVRecord> records = new ArrayList<>(parser.getRecords());
                if (!records.isEmpty()) {
                    records.remove(0);
                }
                return records;
            }
        } catch (IOException e) {
            errors.add("Не удалось прочитать файл");
            return List.of();
        }
    }

    private PageRequest pageOf(int page, int size, String sort) {
        String property = "createdAt";
        Sort.Direction direction = Sort.Direction.DESC;
        if (sort != null && !sort.isBlank()) {
            String[] parts = sort.split(",", 2);
            if (!SORT_FIELDS.contains(parts[0])) {
                throw new IllegalArgumentException("Недопустимое поле сортировки: " + parts[0]);
            }
            property = parts[0];
            if (parts.length > 1 && "asc".equalsIgnoreCase(parts[1].trim())) {
                direction = Sort.Direction.ASC;
            }
        }
        return PageRequest.of(page, size, Sort.by(direction, property));
    }

    private String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private String emptyToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.replace("\uFEFF", "").trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private RentalRequestDTO toDto(RentalRequest e) {
        RentalRequestDTO dto = new RentalRequestDTO();
        dto.setId(e.getId());
        dto.setCarId(e.getCarId());
        dto.setUserId(e.getUserId());
        dto.setStartDate(e.getStartDate());
        dto.setEndDate(e.getEndDate());
        dto.setMonthlyPrice(e.getMonthlyPrice());
        dto.setStatus(e.getStatus());
        dto.setPriority(e.getPriority());
        dto.setIsLongTerm(e.getIsLongTerm());
        dto.setArchived(e.getArchived());
        dto.setNotes(e.getNotes());
        dto.setCreatedAt(e.getCreatedAt());
        return dto;
    }
}