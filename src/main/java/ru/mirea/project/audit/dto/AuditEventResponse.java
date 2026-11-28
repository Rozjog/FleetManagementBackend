package ru.mirea.project.audit.dto;

import ru.mirea.project.audit.enums.AuditAction;
import ru.mirea.project.audit.models.AuditEvent;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AuditEventResponse(
        UUID id,
        UUID actorId,
        AuditAction action,
        String entityType,
        String entityId,
        String description,
        UUID correlationId,
        OffsetDateTime createdAt
) {

    public static AuditEventResponse from(AuditEvent event) {

        return new AuditEventResponse(
                event.getId(),
                event.getActorId(),
                event.getAction(),
                event.getEntityType(),
                event.getEntityId(),
                event.getDescription(),
                event.getCorrelationId(),
                event.getCreatedAt()
        );
    }
}
