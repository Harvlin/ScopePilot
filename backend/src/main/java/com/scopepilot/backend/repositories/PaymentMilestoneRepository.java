package com.scopepilot.backend.repositories;

import com.scopepilot.backend.domain.entities.PaymentMilestone;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PaymentMilestoneRepository extends JpaRepository<PaymentMilestone, Long> {

    List<PaymentMilestone> findByProjectIdOrderByIdAsc(Long projectId);

    Optional<PaymentMilestone> findByIdAndProjectId(Long id, Long projectId);
}
