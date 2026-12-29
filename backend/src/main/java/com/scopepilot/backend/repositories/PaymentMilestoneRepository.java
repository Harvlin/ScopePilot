package com.scopepilot.backend.repositories;

import com.scopepilot.backend.domain.entities.PaymentMilestone;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PaymentMilestoneRepository extends JpaRepository<PaymentMilestone, Long> {

    List<PaymentMilestone> findByProjectIdOrderByIdAsc(Long projectId);

    Optional<PaymentMilestone> findByIdAndProjectId(Long id, Long projectId);

    @Modifying
    @Query("delete from PaymentMilestone p where p.project.id = :projectId")
    void deleteByProjectId(@Param("projectId") Long projectId);
}
