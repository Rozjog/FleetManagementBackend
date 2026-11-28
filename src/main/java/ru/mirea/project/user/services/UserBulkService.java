package ru.mirea.project.user.services;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ru.mirea.project.audit.enums.AuditAction;
import ru.mirea.project.audit.services.AuditService;
import ru.mirea.project.user.dto.UserBulkRequest;
import ru.mirea.project.user.dto.UserBulkResponse;
import ru.mirea.project.user.dto.UserBulkStatusRequest;
import ru.mirea.project.user.enums.UserStatus;
import ru.mirea.project.user.models.User;
import ru.mirea.project.user.repositories.UserRepository;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.function.Consumer;

@Service
public class UserBulkService {

    private final UserRepository userRepository;
    private final AuditService auditService;

    public UserBulkService(
            UserRepository userRepository,
            AuditService auditService
    ) {
        this.userRepository = userRepository;
        this.auditService = auditService;
    }

    @Transactional
    public UserBulkResponse changeStatus(
            UserBulkStatusRequest request
    ) {
        return executeBulk(
                request.userIds(),
                request.status(),
                user -> user.setStatus(request.status()),
                AuditAction.STATUS_CHANGE,
                "Массовое изменение статуса на " + request.status()
        );
    }

    @Transactional
    public UserBulkResponse archiveUsers(
            UserBulkRequest request
    ) {
        return executeBulk(
                request.userIds(),
                null,
                user -> user.setArchived(true),
                AuditAction.ARCHIVE,
                "Клиент архивирован массовой операцией."
        );
    }

    @Transactional
    public UserBulkResponse restoreUsers(
            UserBulkRequest request
    ) {
        return executeBulk(
                request.userIds(),
                null,
                user -> user.setArchived(false),
                AuditAction.RESTORE,
                "Клиент восстановлен массовой операцией."
        );
    }

    private UserBulkResponse executeBulk(
            List<Long> ids,
            UserStatus status,
            Consumer<User> operation,
            AuditAction action,
            String description
    ) {

        Set<Long> uniqueIds = new LinkedHashSet<>(ids);

        if (uniqueIds.size() != ids.size()) {
            throw new IllegalArgumentException(
                    "Список содержит повторяющиеся ID пользователей."
            );
        }

        List<User> users = userRepository.findAllById(uniqueIds);

        Set<Long> foundIds = new HashSet<>();

        for (User user : users) {
            foundIds.add(user.getId());
        }

        List<Long> missingIds = uniqueIds.stream()
                .filter(id -> !foundIds.contains(id))
                .toList();

        if (!missingIds.isEmpty()) {
            throw new NoSuchElementException(
                    "Пользователи не найдены: " + missingIds
            );
        }

        for (User user : users) {
            operation.accept(user);
        }

        userRepository.saveAll(users);

        for (User user : users) {

            auditService.log(
                    action,
                    "USER",
                    user.getId(),
                    description
            );
        }

        return new UserBulkResponse(
                users.size(),
                status,
                List.copyOf(uniqueIds)
        );
    }
}
