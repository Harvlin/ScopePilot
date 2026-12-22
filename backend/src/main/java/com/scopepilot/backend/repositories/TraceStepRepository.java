package com.scopepilot.backend.repositories;

import com.scopepilot.backend.domain.entities.TraceStep;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TraceStepRepository extends JpaRepository<TraceStep, Long> {

    List<TraceStep> findByRunIdOrderBySequenceNoAsc(java.util.UUID runId);

    List<TraceStep> findByRunIdAndSequenceNoGreaterThanOrderBySequenceNoAsc(
            java.util.UUID runId, Integer sequenceNo);
}
