package com.scopepilot.backend.repositories;

import com.scopepilot.backend.domain.entities.TraceStep;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface TraceStepRepository extends JpaRepository<TraceStep, Long> {

    List<TraceStep> findByRunIdOrderBySequenceNoAsc(UUID runId);

    List<TraceStep> findByRunIdAndSequenceNoGreaterThanOrderBySequenceNoAsc(
            UUID runId, Integer sequenceNo);

    @Query("select coalesce(max(t.sequenceNo), 0) from TraceStep t where t.runId = :runId")
    int findMaxSequenceNoByRunId(@Param("runId") UUID runId);

    @Modifying
    @Query("delete from TraceStep t where t.project.id = :projectId or t.runId in (select r.id from AgentRun r where r.project.id = :projectId)")
    void deleteByProjectId(@Param("projectId") Long projectId);
}
