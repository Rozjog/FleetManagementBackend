package ru.mirea.project.audit.services;

import org.slf4j.MDC;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import ru.mirea.project.audit.dto.AuditEventResponse;
import ru.mirea.project.audit.enums.AuditAction;
import ru.mirea.project.audit.filters.CorrelationIdFilter;
import ru.mirea.project.audit.models.AuditEvent;
import ru.mirea.project.audit.repositories.AuditEventRepository;

import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class AuditService {

    private final AuditEventRepository repository;

    private static final Set<String> ALLOWED_SORT_FIELDS =
            Set.of(
                    "createdAt",
                    "action",
                    "entityType",
                    "actorId"
            );

    public AuditService(AuditEventRepository repository) {
        this.repository = repository;
    }

    // Запись изменения данных
    @Transactional(propagation = Propagation.MANDATORY)
    public void log(
            AuditAction action,
            String entityType,
            Object entityId,
            String description
    ) {

        saveEvent(
                getCurrentActorId(),
                action,
                entityType,
                entityId,
                description
        );
    }

    // Успешный вход
    @Transactional(propagation = Propagation.MANDATORY)
    public void logLoginSuccess(UUID accountId) {

        saveEvent(
                accountId,
                AuditAction.LOGIN_SUCCESS,
                "ACCOUNT",
                accountId,
                "Успешный вход в систему."
        );
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logLoginFailure(UUID accountId) {

        saveEvent(
                accountId,
                AuditAction.LOGIN_FAILURE,
                "ACCOUNT",
                accountId,
                "Неудачная попытка входа."
        );
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void logLogout(UUID accountId) {

        saveEvent(
                accountId,
                AuditAction.LOGOUT,
                "ACCOUNT",
                accountId,
                "Сотрудник завершил сессию."
        );
    }

    private void saveEvent(
            UUID actorId,
            AuditAction action,
            String entityType,
            Object entityId,
            String description
    ) {

        AuditEvent event = new AuditEvent();

        event.setActorId(actorId);
        event.setAction(action);
        event.setEntityType(entityType);

        event.setEntityId(
                entityId == null ? null : entityId.toString()
        );

        event.setDescription(description);
        event.setCorrelationId(getCorrelationId());

        repository.save(event);
    }

    private UUID getCurrentActorId() {

        var authentication = SecurityContextHolder
                .getContext()
                .getAuthentication();

        if (authentication != null &&
                authentication.getPrincipal() instanceof Jwt jwt) {

            return UUID.fromString(jwt.getSubject());
        }

        return null;
    }

    private UUID getCorrelationId() {

        String value = MDC.get(
                CorrelationIdFilter.MDC_KEY
        );

        return value == null
                ? UUID.randomUUID()
                : UUID.fromString(value);
    }

    public Page<AuditEventResponse> getEvents(
            String search,
            AuditAction action,
            String entityType,
            UUID actorId,
            UUID correlationId,
            int page,
            int size,
            String sortBy,
            String direction
    ) {

        if (page < 0 || size < 1 || size > 100) {

            throw new IllegalArgumentException(
                    "Некорректные параметры пагинации."
            );
        }

        if (!ALLOWED_SORT_FIELDS.contains(sortBy)) {

            throw new IllegalArgumentException(
                    "Недопустимое поле сортировки."
            );
        }

        Sort sort = Sort.by(
                Sort.Direction.fromString(direction),
                sortBy
        ).and(Sort.by("id"));

        Specification<AuditEvent> specification =
                (root, query, cb) -> cb.conjunction();

        if (search != null && !search.isBlank()) {

            String value = search.trim()
                    .toLowerCase(Locale.ROOT)
                    .replace("\\", "\\\\")
                    .replace("%", "\\%")
                    .replace("_", "\\_");

            String pattern = "%" + value + "%";

            specification = specification.and(
                    (root, query, cb) -> cb.or(

                            cb.like(
                                    cb.lower(root.get("description")),
                                    pattern,
                                    '\\'
                            ),

                            cb.like(
                                    cb.lower(root.get("entityType")),
                                    pattern,
                                    '\\'
                            ),

                            cb.like(
                                    cb.lower(root.get("entityId")),
                                    pattern,
                                    '\\'
                            )
                    )
            );
        }

        if (action != null) {

            specification = specification.and(
                    (root, query, cb) ->
                            cb.equal(root.get("action"), action)
            );
        }

        if (entityType != null && !entityType.isBlank()) {

            specification = specification.and(
                    (root, query, cb) -> cb.equal(
                            root.get("entityType"),
                            entityType.trim().toUpperCase(Locale.ROOT)
                    )
            );
        }

        if (actorId != null) {

            specification = specification.and(
                    (root, query, cb) ->
                            cb.equal(root.get("actorId"), actorId)
            );
        }

        if (correlationId != null) {

            specification = specification.and(
                    (root, query, cb) ->
                            cb.equal(
                                    root.get("correlationId"),
                                    correlationId
                            )
            );
        }

        return repository.findAll(
                specification,
                PageRequest.of(page, size, sort)
        ).map(AuditEventResponse::from);
    }
}
