package ru.mirea.project.audit.controllers;

import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.*;

import ru.mirea.project.audit.dto.AuditEventResponse;
import ru.mirea.project.audit.enums.AuditAction;
import ru.mirea.project.audit.services.AuditService;

import java.util.UUID;

@RestController
@RequestMapping("/api/admin/audit")
public class AuditController {

    private final AuditService auditService;

    public AuditController(AuditService auditService) {
        this.auditService = auditService;
    }

    @GetMapping
    public Page<AuditEventResponse> getEvents(

            @RequestParam(required = false)
            String search,

            @RequestParam(required = false)
            AuditAction action,

            @RequestParam(required = false)
            String entityType,

            @RequestParam(required = false)
            UUID actorId,

            @RequestParam(required = false)
            UUID correlationId,

            @RequestParam(defaultValue = "0")
            int page,

            @RequestParam(defaultValue = "20")
            int size,

            @RequestParam(defaultValue = "createdAt")
            String sortBy,

            @RequestParam(defaultValue = "desc")
            String direction

    ) {

        return auditService.getEvents(
                search,
                action,
                entityType,
                actorId,
                correlationId,
                page,
                size,
                sortBy,
                direction
        );
    }
}
