package com.scopepilot.backend.repositories;

import com.scopepilot.backend.domain.entities.Finding;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface FindingRepository extends JpaRepository<Finding, Long> {

    List<Finding> findByProjectIdOrderByIdAsc(Long projectId);

    Optional<Finding> findByIdAndProjectId(Long id, Long projectId);

    @Modifying
    @Query("delete from Finding f where f.project.id = :projectId")
    void deleteByProjectId(@Param("projectId") Long projectId);
}
