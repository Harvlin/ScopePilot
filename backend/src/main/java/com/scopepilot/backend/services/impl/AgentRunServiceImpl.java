package com.scopepilot.backend.services.impl;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import com.scopepilot.backend.domain.dto.AgentRunResumeRequest;
import com.scopepilot.backend.domain.dto.AgentRunResponse;
import com.scopepilot.backend.domain.dto.AgentRunStartRequest;
import com.scopepilot.backend.domain.dto.RunStepPollResponse;
import com.scopepilot.backend.domain.dto.TraceStepResponse;
import com.scopepilot.backend.domain.entities.AgentRun;
import com.scopepilot.backend.domain.entities.Project;
import com.scopepilot.backend.domain.entities.TraceStep;
import com.scopepilot.backend.domain.enums.AgentRunStatus;
import com.scopepilot.backend.domain.enums.TracePhase;
import com.scopepilot.backend.exceptions.InvalidRequestException;
import com.scopepilot.backend.exceptions.ResourceNotFoundException;
import com.scopepilot.backend.mappers.AgentRunMapper;
import com.scopepilot.backend.mappers.TraceStepMapper;
import com.scopepilot.backend.repositories.AgentRunRepository;
import com.scopepilot.backend.repositories.ProjectRepository;
import com.scopepilot.backend.repositories.TraceStepRepository;
import com.scopepilot.backend.services.AgentRunService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AgentRunServiceImpl implements AgentRunService {

    private static final int MAX_PHASE_STEPS = 6;
    private static final int MAX_TOTAL_STEPS = 12;

    private final ProjectRepository projectRepository;
    private final AgentRunRepository agentRunRepository;
    private final TraceStepRepository traceStepRepository;
    private final AgentRunMapper agentRunMapper;
    private final TraceStepMapper traceStepMapper;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional
    public AgentRunResponse createRun(Long projectId, AgentRunStartRequest request) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));
        String inputPayload;
        try {
            inputPayload = objectMapper.writeValueAsString(request);
        } catch (JacksonException exception) {
            throw new InvalidRequestException("Run input could not be serialized");
        }
        AgentRun run = agentRunRepository.save(AgentRun.builder()
                .id(UUID.randomUUID())
                .project(project)
                .goal(request.goal().trim())
                .inputPayload(inputPayload)
                .status(AgentRunStatus.QUEUED)
                .investigationStepCount(0)
                .actionStepCount(0)
                .totalStepCount(0)
                .build());
        return agentRunMapper.toResponse(run);
    }

    @Override
    @Transactional
    public ResumedRun prepareResume(UUID runId, AgentRunResumeRequest request) {
        AgentRun run = requireRun(runId);
        if (run.getStatus() != AgentRunStatus.WAITING_FOR_USER) {
            throw new InvalidRequestException("Only WAITING_FOR_USER runs can be resumed");
        }
        AgentRunStartRequest originalRequest;
        try {
            originalRequest = objectMapper.readValue(run.getInputPayload(), AgentRunStartRequest.class);
        } catch (JacksonException exception) {
            throw new InvalidRequestException("Stored run input could not be parsed");
        }
        run.setStatus(AgentRunStatus.RUNNING);
        run.setErrorMessage(null);
        return new ResumedRun(agentRunMapper.toResponse(agentRunRepository.save(run)), originalRequest);
    }

    @Override
    @Transactional(readOnly = true)
    public AgentRunResponse getRun(UUID runId) {
        return agentRunMapper.toResponse(requireRun(runId));
    }

    @Override
    @Transactional(readOnly = true)
    public RunStepPollResponse pollSteps(UUID runId, int afterSequence) {
        if (afterSequence < -1) {
            throw new InvalidRequestException("afterSequence must be -1 or greater");
        }
        AgentRun run = requireRun(runId);
        return new RunStepPollResponse(
                agentRunMapper.toResponse(run),
                traceStepMapper.toResponses(
                        traceStepRepository.findByRunIdAndSequenceNoGreaterThanOrderBySequenceNoAsc(
                                runId, afterSequence)));
    }

    @Override
    @Transactional
    public TraceStepResponse persistStep(
            UUID runId,
            TracePhase phase,
            String tool,
            String arguments,
            String resultSummary,
            String reasoning,
            long durationMs) {
        AgentRun run = requireRun(runId);
        int phaseCount = phase == TracePhase.INVESTIGATION
                ? run.getInvestigationStepCount()
                : run.getActionStepCount();
        if (phaseCount >= MAX_PHASE_STEPS || run.getTotalStepCount() >= MAX_TOTAL_STEPS) {
            throw new InvalidRequestException("Agent run step cap has been reached");
        }

        TraceStep traceStep = traceStepRepository.save(TraceStep.builder()
                .runId(runId)
                .project(run.getProject())
                .phase(phase)
                .sequenceNo(run.getTotalStepCount() + 1)
                .tool(tool)
                .args(arguments)
                .resultSummary(resultSummary)
                .reasoning(reasoning)
                .durationMs(durationMs)
                .build());
        if (phase == TracePhase.INVESTIGATION) {
            run.setInvestigationStepCount(phaseCount + 1);
        } else {
            run.setActionStepCount(phaseCount + 1);
        }
        run.setTotalStepCount(run.getTotalStepCount() + 1);
        run.setCurrentPhase(phase);
        return traceStepMapper.toResponse(traceStep);
    }

    @Override
    @Transactional
    public void updateStatus(UUID runId, AgentRunStatus status, TracePhase phase, String errorMessage) {
        AgentRun run = requireRun(runId);
        run.setStatus(status);
        run.setCurrentPhase(phase);
        run.setErrorMessage(errorMessage);
    }

    private AgentRun requireRun(UUID runId) {
        return agentRunRepository.findById(runId)
                .orElseThrow(() -> new ResourceNotFoundException("Agent run not found: " + runId));
    }
}
