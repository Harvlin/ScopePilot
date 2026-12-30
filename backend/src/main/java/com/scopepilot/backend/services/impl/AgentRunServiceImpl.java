package com.scopepilot.backend.services.impl;

import com.scopepilot.backend.domain.dto.ActionResponse;
import com.scopepilot.backend.domain.dto.AgentRunExportResponse;
import com.scopepilot.backend.domain.dto.AgentRunResumeRequest;
import com.scopepilot.backend.domain.dto.AgentRunResponse;
import com.scopepilot.backend.domain.dto.AgentRunStartRequest;
import com.scopepilot.backend.domain.dto.AuditDisclaimer;
import com.scopepilot.backend.domain.dto.FindingResponse;
import com.scopepilot.backend.domain.dto.HiddenBillResponse;
import com.scopepilot.backend.domain.dto.RunStepPollResponse;
import com.scopepilot.backend.domain.dto.TraceStepResponse;
import com.scopepilot.backend.domain.entities.AgentRun;
import com.scopepilot.backend.domain.entities.AgreementItem;
import com.scopepilot.backend.domain.entities.Project;
import com.scopepilot.backend.domain.entities.RateCardItem;
import com.scopepilot.backend.domain.entities.TraceStep;
import com.scopepilot.backend.domain.enums.AgentRunStatus;
import com.scopepilot.backend.domain.enums.AgreementItemType;
import com.scopepilot.backend.domain.enums.ConfirmationStatus;
import com.scopepilot.backend.domain.enums.TracePhase;
import com.scopepilot.backend.exceptions.InvalidRequestException;
import com.scopepilot.backend.exceptions.ResourceNotFoundException;
import com.scopepilot.backend.mappers.ActionMapper;
import com.scopepilot.backend.mappers.AgentRunMapper;
import com.scopepilot.backend.mappers.FindingMapper;
import com.scopepilot.backend.mappers.TraceStepMapper;
import com.scopepilot.backend.repositories.ActionRepository;
import com.scopepilot.backend.repositories.AgentRunRepository;
import com.scopepilot.backend.repositories.AgreementItemRepository;
import com.scopepilot.backend.repositories.FindingRepository;
import com.scopepilot.backend.repositories.ProjectRepository;
import com.scopepilot.backend.repositories.RateCardItemRepository;
import com.scopepilot.backend.repositories.TraceStepRepository;
import com.scopepilot.backend.services.AgentRunService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class AgentRunServiceImpl implements AgentRunService {

    private static final int MAX_COMPATIBILITY_STEP_COUNT = 6;
    private static final int MAX_TRIAGE_STEPS = 6;
    private static final int MAX_IMPACT_ACTION_STEPS = 8;
    private static final int DEFAULT_MAX_BUDGET = 25;

    private final ProjectRepository projectRepository;
    private final AgentRunRepository agentRunRepository;
    private final TraceStepRepository traceStepRepository;
    private final RateCardItemRepository rateCardItemRepository;
    private final AgreementItemRepository agreementItemRepository;
    private final FindingRepository findingRepository;
    private final ActionRepository actionRepository;
    private final AgentRunMapper agentRunMapper;
    private final TraceStepMapper traceStepMapper;
    private final FindingMapper findingMapper;
    private final ActionMapper actionMapper;
    private final AgreementExtractor agreementExtractor;
    private final HistoryInvestigationService historyInvestigationService;
    private final ObjectMapper objectMapper;

    @Autowired
    public AgentRunServiceImpl(
            ProjectRepository projectRepository,
            AgentRunRepository agentRunRepository,
            TraceStepRepository traceStepRepository,
            RateCardItemRepository rateCardItemRepository,
            AgreementItemRepository agreementItemRepository,
            FindingRepository findingRepository,
            ActionRepository actionRepository,
            AgentRunMapper agentRunMapper,
            TraceStepMapper traceStepMapper,
            FindingMapper findingMapper,
            ActionMapper actionMapper,
            AgreementExtractor agreementExtractor,
            HistoryInvestigationService historyInvestigationService,
            ObjectMapper objectMapper) {
        this.projectRepository = projectRepository;
        this.agentRunRepository = agentRunRepository;
        this.traceStepRepository = traceStepRepository;
        this.rateCardItemRepository = rateCardItemRepository;
        this.agreementItemRepository = agreementItemRepository;
        this.findingRepository = findingRepository;
        this.actionRepository = actionRepository;
        this.agentRunMapper = agentRunMapper;
        this.traceStepMapper = traceStepMapper;
        this.findingMapper = findingMapper;
        this.actionMapper = actionMapper;
        this.agreementExtractor = agreementExtractor;
        this.historyInvestigationService = historyInvestigationService;
        this.objectMapper = objectMapper;
    }

    public AgentRunServiceImpl(
            ProjectRepository projectRepository,
            AgentRunRepository agentRunRepository,
            TraceStepRepository traceStepRepository,
            AgentRunMapper agentRunMapper,
            TraceStepMapper traceStepMapper,
            ObjectMapper objectMapper) {
        this(projectRepository, agentRunRepository, traceStepRepository,
                null, null, null, null,
                agentRunMapper, traceStepMapper, null, null, null, null, objectMapper);
    }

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
                .maxBudget(DEFAULT_MAX_BUDGET)
                .usedBudget(0)
                .partialResult(false)
                .promptTokens(0)
                .outputTokens(0)
                .totalTokens(0)
                .build());
        return agentRunMapper.toResponse(run);
    }

    @Override
    @Transactional
    public ResumedRun prepareResume(UUID runId, AgentRunResumeRequest request) {
        AgentRun run = requireRunWithLock(runId);
        if (run.getStatus() != AgentRunStatus.WAITING_FOR_USER) {
            throw new InvalidRequestException("Only WAITING_FOR_USER runs can be resumed");
        }
        AgentRunStartRequest originalRequest;
        try {
            originalRequest = objectMapper.readValue(run.getInputPayload(), AgentRunStartRequest.class);
        } catch (JacksonException exception) {
            throw new InvalidRequestException("Stored run input could not be parsed");
        }

        // Scenario 1: Persist missing EffortCatalog work type & hours supplied via ask_user.
        List<String> updatedImpactItems = originalRequest.impactItems() != null
                ? new ArrayList<>(originalRequest.impactItems())
                : new ArrayList<>();
        if (request.impactItems() != null && !request.impactItems().isEmpty()) {
            updatedImpactItems = new ArrayList<>(request.impactItems());
        }
        if (request.estimatedHours() != null) {
            String workType = request.workType() != null && !request.workType().isBlank()
                    ? request.workType().trim()
                    : (!updatedImpactItems.isEmpty() ? updatedImpactItems.getFirst() : request.answer().trim());
            if (rateCardItemRepository != null) {
                boolean exists = rateCardItemRepository.findByProjectIdOrderByIdAsc(run.getProject().getId())
                        .stream()
                        .anyMatch(item -> item.getDescription().equalsIgnoreCase(workType));
                if (!exists) {
                    rateCardItemRepository.save(RateCardItem.builder()
                            .project(run.getProject())
                            .category("Custom")
                            .description(workType)
                            .standardHours(request.estimatedHours())
                            .build());
                }
            }
            if (!updatedImpactItems.contains(workType)) {
                updatedImpactItems.add(workType);
            }
        }

        // Scenario 2: Persist supplemental brief/document note supplied via ask_user.
        String updatedDocText = originalRequest.documentText();
        if (request.supplementalText() != null && !request.supplementalText().isBlank()) {
            String note = request.supplementalText().trim();
            updatedDocText = (updatedDocText == null || updatedDocText.isBlank())
                    ? note
                    : updatedDocText + "\n\n[Supplemental Brief]\n" + note;
            if (agreementItemRepository != null) {
                List<AgreementItem> extracted = agreementExtractor != null
                        ? agreementExtractor.extractItems(
                                run.getProject(), List.of(new PdfTextExtractor.ExtractedPage(1, note)))
                        : List.of();
                if (!extracted.isEmpty()) {
                    agreementItemRepository.saveAll(extracted);
                } else {
                    agreementItemRepository.save(AgreementItem.builder()
                            .project(run.getProject())
                            .type(AgreementItemType.DELIVERABLE)
                            .value(note.length() > 1000 ? note.substring(0, 1000) : note)
                            .sourceQuote(note)
                            .page(1)
                            .confirmationStatus(ConfirmationStatus.CONFIRMED)
                            .build());
                }
            }
        }

        AgentRunStartRequest enrichedRequest = new AgentRunStartRequest(
                originalRequest.goal(),
                updatedDocText,
                originalRequest.chatKeyword(),
                updatedImpactItems.isEmpty() ? null : List.copyOf(updatedImpactItems));
        try {
            run.setInputPayload(objectMapper.writeValueAsString(enrichedRequest));
        } catch (JacksonException exception) {
            throw new InvalidRequestException("Updated run input could not be serialized");
        }
        run.setStatus(AgentRunStatus.RUNNING);
        run.setErrorMessage(null);
        return new ResumedRun(agentRunMapper.toResponse(agentRunRepository.save(run)), enrichedRequest);
    }

    @Override
    @Transactional(readOnly = true)
    public AgentRunResponse getRun(UUID runId) {
        return agentRunMapper.toResponse(requireRun(runId));
    }

    @Override
    @Transactional(readOnly = true)
    public AgentRunExportResponse exportRun(UUID runId) {
        AgentRun run = requireRun(runId);
        Long projectId = run.getProject().getId();
        List<TraceStepResponse> steps = traceStepMapper.toResponses(
                traceStepRepository.findByRunIdOrderBySequenceNoAsc(runId));
        List<FindingResponse> findings = findingRepository != null && findingMapper != null
                ? findingMapper.toResponses(findingRepository.findByProjectIdOrderByIdAsc(projectId))
                : List.of();
        List<ActionResponse> actions = actionRepository != null && actionMapper != null
                ? actionMapper.toResponses(actionRepository.findByFindingProjectIdOrderByIdAsc(projectId))
                : List.of();
        HiddenBillResponse hiddenBill = historyInvestigationService != null
                ? historyInvestigationService.computeHiddenBill(projectId)
                : new HiddenBillResponse(projectId, BigDecimal.ZERO, BigDecimal.ZERO, 0, 0,
                        List.of(), AuditDisclaimer.ESTIMATE_ONLY);
        return new AgentRunExportResponse(
                agentRunMapper.toResponse(run),
                steps,
                findings,
                actions,
                hiddenBill,
                AuditDisclaimer.ESTIMATE_ONLY);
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
        AgentRun run = requireRunWithLock(runId);
        int maxBudget = run.getMaxBudget() != null ? run.getMaxBudget() : DEFAULT_MAX_BUDGET;
        int usedBudget = run.getUsedBudget() != null ? run.getUsedBudget() : run.getTotalStepCount();

        if (phase == TracePhase.INVESTIGATION || phase == TracePhase.ACTION) {
            int phaseCount = phase == TracePhase.INVESTIGATION
                    ? run.getInvestigationStepCount()
                    : run.getActionStepCount();
            if (phaseCount >= MAX_COMPATIBILITY_STEP_COUNT || usedBudget >= maxBudget) {
                throw new InvalidRequestException("Agent run step cap has been reached");
            }
            if (phase == TracePhase.INVESTIGATION) {
                run.setInvestigationStepCount(phaseCount + 1);
            } else {
                run.setActionStepCount(phaseCount + 1);
            }
        } else {
            if (usedBudget >= maxBudget) {
                throw new InvalidRequestException("Agent run step budget (25) has been reached");
            }
            if (phase == TracePhase.TRIAGE && run.getInvestigationStepCount() >= MAX_TRIAGE_STEPS) {
                throw new InvalidRequestException("Triage phase step cap (6) has been reached");
            }
            if (phase == TracePhase.IMPACT_AND_ACTION && run.getActionStepCount() >= MAX_IMPACT_ACTION_STEPS) {
                throw new InvalidRequestException("Impact & action phase step cap (8) has been reached");
            }
            if (phase == TracePhase.TRIAGE) {
                run.setInvestigationStepCount(run.getInvestigationStepCount() + 1);
            } else if (phase == TracePhase.IMPACT_AND_ACTION) {
                run.setActionStepCount(run.getActionStepCount() + 1);
            }
        }

        int maxSeq = traceStepRepository.findMaxSequenceNoByRunId(runId);
        int nextSeq = Math.max(run.getTotalStepCount(), maxSeq) + 1;
        int newUsed = usedBudget + 1;
        int remainingBudget = Math.max(0, maxBudget - newUsed);

        TraceStep traceStep = traceStepRepository.save(TraceStep.builder()
                .runId(runId)
                .project(run.getProject())
                .phase(phase)
                .sequenceNo(nextSeq)
                .tool(tool)
                .args(arguments)
                .resultSummary(resultSummary)
                .reasoning(reasoning)
                .durationMs(durationMs)
                .remainingBudget(remainingBudget)
                .build());

        run.setTotalStepCount(run.getTotalStepCount() + 1);
        run.setUsedBudget(newUsed);
        run.setCurrentPhase(phase);
        run.setPhase(phase);
        return traceStepMapper.toResponse(traceStep);
    }

    @Override
    @Transactional
    public void updateStatus(UUID runId, AgentRunStatus status, TracePhase phase, String errorMessage) {
        AgentRun run = requireRunWithLock(runId);
        run.setStatus(status);
        run.setCurrentPhase(phase);
        run.setPhase(phase);
        run.setErrorMessage(errorMessage);
    }

    @Override
    @Transactional
    public void markPartialCompletion(UUID runId, AgentRunStatus status, TracePhase phase, String partialReason) {
        AgentRun run = requireRunWithLock(runId);
        run.setStatus(status);
        run.setCurrentPhase(phase);
        run.setPhase(phase);
        run.setPartialResult(true);
        run.setPartialReason(partialReason);
    }

    @Override
    @Transactional
    public void recordRunMetrics(
            UUID runId,
            int promptTokens,
            int outputTokens,
            int totalTokens,
            long totalDurationMs) {
        AgentRun run = requireRunWithLock(runId);
        int priorPrompt = run.getPromptTokens() == null ? 0 : run.getPromptTokens();
        int priorOutput = run.getOutputTokens() == null ? 0 : run.getOutputTokens();
        int priorTotal = run.getTotalTokens() == null ? 0 : run.getTotalTokens();
        long priorDuration = run.getTotalDurationMs() == null ? 0L : run.getTotalDurationMs();
        run.setPromptTokens(priorPrompt + promptTokens);
        run.setOutputTokens(priorOutput + outputTokens);
        run.setTotalTokens(priorTotal + totalTokens);
        run.setTotalDurationMs(priorDuration + Math.max(0L, totalDurationMs));
    }

    private AgentRun requireRun(UUID runId) {
        return agentRunRepository.findById(runId)
                .orElseThrow(() -> new ResourceNotFoundException("Agent run not found: " + runId));
    }

    private AgentRun requireRunWithLock(UUID runId) {
        return agentRunRepository.findWithLockById(runId)
                .or(() -> agentRunRepository.findById(runId))
                .orElseThrow(() -> new ResourceNotFoundException("Agent run not found: " + runId));
    }
}
