package com.scopepilot.backend.repositories;

import com.scopepilot.backend.domain.entities.Project;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ProjectRepository extends JpaRepository<Project, Long> {

    Optional<Project> findByDemoKey(String demoKey);

    List<Project> findAllByOrderByIdAsc();

    List<Project> findByDemoTrue();
}
