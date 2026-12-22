package com.scopepilot.backend.repositories;

import com.scopepilot.backend.domain.entities.Finding;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FindingRepository extends JpaRepository<Finding, Long> {

    List<Finding> findByProjectIdOrderByIdAsc(Long projectId);

    Optional<Finding> findByIdAndProjectId(Long id, Long projectId);
}
