package com.scopepilot.backend.repositories;

import com.scopepilot.backend.domain.entities.AgentRun;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface AgentRunRepository extends JpaRepository<AgentRun, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from AgentRun r where r.id = :runId")
    Optional<AgentRun> findWithLockById(@Param("runId") UUID runId);

    @Modifying
    @Query("delete from AgentRun r where r.project.id = :projectId")
    void deleteByProjectId(@Param("projectId") Long projectId);
}
