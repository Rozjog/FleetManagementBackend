package ru.mirea.project.audit.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import ru.mirea.project.audit.models.AuditEvent;

import java.util.UUID;

public interface AuditEventRepository extends
        JpaRepository<AuditEvent, UUID>,
        JpaSpecificationExecutor<AuditEvent> {
}