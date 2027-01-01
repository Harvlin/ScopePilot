package com.scopepilot.backend.repositories;

import com.scopepilot.backend.domain.entities.Project;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ProjectRepository extends JpaRepository<Project, Long> {

    Optional<Project> findByDemoKey(String demoKey);

    Optional<Project> findByOwnerKeyAndDemoKey(String ownerKey, String demoKey);

    Optional<Project> findByIdAndOwnerKey(Long id, String ownerKey);

    List<Project> findAllByOrderByIdAsc();

    List<Project> findByOwnerKeyOrderByIdAsc(String ownerKey);

    List<Project> findByDemoTrue();

    List<Project> findByOwnerKeyAndDemoTrue(String ownerKey);
}
