package com.scopepilot.backend.repositories;

import com.scopepilot.backend.domain.entities.AgreementItem;
import com.scopepilot.backend.domain.enums.ConfirmationStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AgreementItemRepository extends JpaRepository<AgreementItem, Long> {

    List<AgreementItem> findByProjectIdOrderByIdAsc(Long projectId);

    Optional<AgreementItem> findByIdAndProjectId(Long id, Long projectId);

    List<AgreementItem> findByProjectIdAndConfirmationStatusOrderByIdAsc(
            Long projectId, ConfirmationStatus confirmationStatus);
}
