package ru.mirea.project.request.repositories;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import ru.mirea.project.request.enums.RequestStatus;
import ru.mirea.project.request.models.RentalRequest;

import java.util.UUID;

public interface RentalRequestRepository
        extends JpaRepository<RentalRequest, UUID>, JpaSpecificationExecutor<RentalRequest> {

    Page<RentalRequest> findByArchivedFalse(Pageable pageable);

    Page<RentalRequest> findByStatusAndArchivedFalse(RequestStatus status, Pageable pageable);

    boolean existsByExternalId(String externalId);

    long countByStatusAndArchivedFalse(RequestStatus status);
}