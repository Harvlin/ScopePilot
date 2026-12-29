package com.scopepilot.backend.mappers;

import com.scopepilot.backend.domain.dto.AgentRunResponse;
import com.scopepilot.backend.domain.dto.AuditDisclaimer;
import com.scopepilot.backend.domain.entities.AgentRun;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface AgentRunMapper {

    @Mapping(source = "id", target = "runId")
    @Mapping(source = "project.id", target = "projectId")
    @Mapping(target = "remainingBudget",
            expression = "java(Math.max(0, (agentRun.getMaxBudget() != null ? agentRun.getMaxBudget() : 25) - (agentRun.getUsedBudget() != null ? agentRun.getUsedBudget() : 0)))")
    @Mapping(target = "disclaimer", constant = AuditDisclaimer.ESTIMATE_ONLY)
    AgentRunResponse toResponse(AgentRun agentRun);
}
