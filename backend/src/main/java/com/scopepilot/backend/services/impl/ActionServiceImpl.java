package com.scopepilot.backend.services.impl;

import com.scopepilot.backend.domain.dto.ActionApprovalResponse;
import com.scopepilot.backend.domain.dto.ActionCreateRequest;
import com.scopepilot.backend.domain.dto.ActionDraftUpdateRequest;
import com.scopepilot.backend.domain.dto.ActionExecuteRequest;
import com.scopepilot.backend.domain.dto.ActionExecutionResponse;
import com.scopepilot.backend.domain.dto.ActionResponse;
import com.scopepilot.backend.domain.dto.AgentRunStartRequest;
import com.scopepilot.backend.domain.dto.AuditDisclaimer;
import com.scopepilot.backend.domain.dto.ReminderResponse;
import com.scopepilot.backend.domain.dto.StrategySelectionRequest;
import com.scopepilot.backend.domain.dto.TraceStepResponse;
import com.scopepilot.backend.domain.entities.Action;
import com.scopepilot.backend.domain.entities.AgentRun;
import com.scopepilot.backend.domain.entities.Finding;
import com.scopepilot.backend.domain.entities.TraceStep;
import com.scopepilot.backend.domain.enums.ActionStatus;
import com.scopepilot.backend.domain.enums.ActionTier;
import com.scopepilot.backend.domain.enums.ActionType;
import com.scopepilot.backend.domain.enums.FindingStatus;
import com.scopepilot.backend.domain.enums.FindingType;
import com.scopepilot.backend.domain.enums.ResolvedStrategy;
import com.scopepilot.backend.domain.enums.TracePhase;
import com.scopepilot.backend.exceptions.ApprovalRequiredException;
import com.scopepilot.backend.exceptions.ConflictException;
import com.scopepilot.backend.exceptions.InvalidRequestException;
import com.scopepilot.backend.exceptions.ResourceNotFoundException;
import com.scopepilot.backend.mappers.ActionMapper;
import com.scopepilot.backend.repositories.ActionRepository;
import com.scopepilot.backend.repositories.AgentRunRepository;
import com.scopepilot.backend.repositories.FindingRepository;
import com.scopepilot.backend.repositories.ProjectRepository;
import com.scopepilot.backend.repositories.TraceStepRepository;
import com.scopepilot.backend.services.ActionService;
import com.scopepilot.backend.services.ApprovalTokenService;
import com.scopepilot.backend.validators.DraftMessageGuardrail;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ActionServiceImpl implements ActionService {

    private final ProjectRepository projectRepository;
    private final FindingRepository findingRepository;
    private final ActionRepository actionRepository;
    private final AgentRunRepository agentRunRepository;
    private final TraceStepRepository traceStepRepository;
    private final ActionMapper actionMapper;
    private final ApprovalTokenService approvalTokenService;
    private final StrategyDraftComposer strategyDraftComposer;
    private final DraftMessageGuardrail draftMessageGuardrail;
    private final ChangeOrderPdfGenerator changeOrderPdfGenerator;
    private final AgentToolRegistry agentToolRegistry;
    private final RunEventPublisher runEventPublisher;
    private final TransactionTemplate transactionTemplate;

    @Autowired
    public ActionServiceImpl(
            ProjectRepository projectRepository,
            FindingRepository findingRepository,
            ActionRepository actionRepository,
            AgentRunRepository agentRunRepository,
            TraceStepRepository traceStepRepository,
            ActionMapper actionMapper,
            ApprovalTokenService approvalTokenService,
            StrategyDraftComposer strategyDraftComposer,
            DraftMessageGuardrail draftMessageGuardrail,
            ChangeOrderPdfGenerator changeOrderPdfGenerator,
            AgentToolRegistry agentToolRegistry,
            RunEventPublisher runEventPublisher,
            TransactionTemplate transactionTemplate) {
        this.projectRepository = projectRepository;
        this.findingRepository = findingRepository;
        this.actionRepository = actionRepository;
        this.agentRunRepository = agentRunRepository;
        this.traceStepRepository = traceStepRepository;
        this.actionMapper = actionMapper;
        this.approvalTokenService = approvalTokenService;
        this.strategyDraftComposer = strategyDraftComposer;
        this.draftMessageGuardrail = draftMessageGuardrail;
        this.changeOrderPdfGenerator = changeOrderPdfGenerator;
        this.agentToolRegistry = agentToolRegistry;
        this.runEventPublisher = runEventPublisher;
        this.transactionTemplate = transactionTemplate;
    }

    public ActionServiceImpl(
            ProjectRepository projectRepository,
            FindingRepository findingRepository,
            ActionRepository actionRepository,
            TraceStepRepository traceStepRepository,
            ActionMapper actionMapper,
            ApprovalTokenService approvalTokenService,
            StrategyDraftComposer strategyDraftComposer,
            DraftMessageGuardrail draftMessageGuardrail,
            ChangeOrderPdfGenerator changeOrderPdfGenerator,
            AgentToolRegistry agentToolRegistry,
            RunEventPublisher runEventPublisher,
            TransactionTemplate transactionTemplate) {
        this(projectRepository, findingRepository, actionRepository, null, traceStepRepository,
                actionMapper, approvalTokenService, strategyDraftComposer, draftMessageGuardrail,
                changeOrderPdfGenerator, agentToolRegistry, runEventPublisher, transactionTemplate);
    }

    @Override
    @Transactional
    public List<ActionResponse> selectStrategy(Long projectId, Long findingId, StrategySelectionRequest request) {
        Finding finding = requireFinding(projectId, findingId);
        return applyStrategy(finding, request);
    }

    @Override
    @Transactional
    public List<ActionResponse> resolveFinding(Long findingId, StrategySelectionRequest request) {
        Finding finding = findingRepository.findById(findingId)
                .orElseThrow(() -> new ResourceNotFoundException("Finding not found: " + findingId));
        return applyStrategy(finding, request);
    }

    private List<ActionResponse> applyStrategy(Finding finding, StrategySelectionRequest request) {
        if (finding.getType() != FindingType.IMPLICIT_COMMITMENT) {
            throw new InvalidRequestException("Strategy selection applies only to IMPLICIT_COMMITMENT findings");
        }
        finding.setResolvedStrategy(request.strategy());
        finding.setCommitmentResponseOption(request.strategy());
        findingRepository.save(finding);

        List<ActionType> types = switch (request.strategy()) {
            case ABSORB_AND_LOG -> List.of(ActionType.UPDATE_LEDGER, ActionType.DRAFT_MESSAGE);
            case LIGHTLY_NEGOTIATE -> List.of(ActionType.DRAFT_MESSAGE, ActionType.SEND_EMAIL);
            case POLITELY_RESET -> List.of(
                    ActionType.DRAFT_CHANGE_ORDER,
                    ActionType.DRAFT_MESSAGE,
                    ActionType.FINALIZE_CHANGE_ORDER,
                    ActionType.SEND_EMAIL);
        };

        List<Action> created = new ArrayList<>();
        for (ActionType type : types) {
            String draft = strategyDraftComposer.compose(finding, type, request.strategy(), request.tone());
            draftMessageGuardrail.validate(draft);
            created.add(actionRepository.save(buildDraftAction(finding, type, draft)));
        }
        return actionMapper.toResponses(created);
    }

    @Override
    @Transactional
    public ActionResponse createAction(Long projectId, Long findingId, ActionCreateRequest request) {
        Finding finding = requireFinding(projectId, findingId);
        ResolvedStrategy effectiveStrategy = request.strategy() != null
                ? request.strategy()
                : finding.getResolvedStrategy();
        if (request.strategy() != null && finding.getType() == FindingType.IMPLICIT_COMMITMENT) {
            finding.setResolvedStrategy(request.strategy());
            finding.setCommitmentResponseOption(request.strategy());
            findingRepository.save(finding);
        }

        if (finding.getType() == FindingType.IMPLICIT_COMMITMENT
                && (request.type() == ActionType.DRAFT_MESSAGE || request.type() == ActionType.SEND_EMAIL)
                && effectiveStrategy == null) {
            throw new InvalidRequestException(
                    "Select an implicit-commitment strategy (ABSORB_AND_LOG, LIGHTLY_NEGOTIATE, or POLITELY_RESET) before drafting a reply");
        }

        String draftContent = request.customDraftContent() != null && !request.customDraftContent().isBlank()
                ? request.customDraftContent().trim()
                : strategyDraftComposer.compose(finding, request.type(), effectiveStrategy, request.tone());
        draftMessageGuardrail.validate(draftContent);

        Action saved = actionRepository.save(buildDraftAction(finding, request.type(), draftContent));
        return actionMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ActionResponse> getProjectActions(Long projectId) {
        if (!projectRepository.existsById(projectId)) {
            throw new ResourceNotFoundException("Project not found: " + projectId);
        }
        return actionMapper.toResponses(actionRepository.findByFindingProjectIdOrderByIdAsc(projectId));
    }

    @Override
    @Transactional(readOnly = true)
    public ActionResponse getAction(Long actionId) {
        return actionMapper.toResponse(requireAction(actionId));
    }

    @Override
    @Transactional
    public ActionResponse updateDraft(Long actionId, ActionDraftUpdateRequest request) {
        Action action = requireAction(actionId);
        String trimmed = request.draftContent().trim();
        draftMessageGuardrail.validate(trimmed);
        Action updated = approvalTokenService.invalidateOnDraftEdit(action, trimmed);
        return actionMapper.toResponse(updated);
    }

    @Override
    @Transactional
    public ActionApprovalResponse approveAction(Long actionId) {
        Action approved = approvalTokenService.approveAndMint(actionId);
        return new ActionApprovalResponse(
                actionMapper.toResponse(approved),
                approved.getApprovalTokenId(),
                approved.getTokenExpiresAt(),
                approved.getPayloadHash(),
                AuditDisclaimer.ESTIMATE_ONLY);
    }

    @Override
    @Transactional
    public ActionResponse rejectAction(Long actionId) {
        Action action = requireAction(actionId);
        if (action.getStatus() == ActionStatus.EXECUTED) {
            throw new InvalidRequestException("Executed actions cannot be rejected");
        }
        action.setStatus(ActionStatus.REJECTED);
        action.setApprovalTokenId(null);
        action.setTokenExpiresAt(null);
        action.setApprovedAt(null);
        return actionMapper.toResponse(actionRepository.save(action));
    }

    @Override
    public ActionExecutionResponse executeAction(Long actionId, ActionExecuteRequest request) {
        Action lockedAction = transactionTemplate != null
                ? transactionTemplate.execute(status -> lockAndValidateExecutable(actionId))
                : null;
        Action action = lockedAction != null ? lockedAction : lockAndValidateExecutable(actionId);
        Long resolvedActionId = action.getId();

        ActionExecuteRequest effectiveRequest = request == null
                ? new ActionExecuteRequest(null, null, null, null, null, null)
                : request;
        Long projectId = action.getFinding().getProject().getId();
        UUID traceRunId = effectiveRequest.runId() != null ? effectiveRequest.runId() : UUID.randomUUID();
        AgentToolContext context = new AgentToolContext(
                traceRunId,
                projectId,
                new AgentRunStartRequest("Execute action " + actionId, null, null, null));

        String toolName = toolNameFor(action.getType());
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("actionId", action.getId());
        args.put("findingId", action.getFinding().getId());
        args.put("draftContent", action.getDraftContent());
        if (effectiveRequest.approvalToken() != null) {
            args.put("approvalToken", effectiveRequest.approvalToken());
        }
        if (effectiveRequest.expectedPayloadHash() != null) {
            args.put("expectedPayloadHash", effectiveRequest.expectedPayloadHash());
        }
        if (effectiveRequest.recipientEmail() != null) {
            args.put("recipientEmail", effectiveRequest.recipientEmail());
        }
        if (effectiveRequest.recipientPhone() != null) {
            args.put("recipientPhone", effectiveRequest.recipientPhone());
        }
        if (effectiveRequest.simulateEmailFailures() != null) {
            args.put("simulateEmailFailures", effectiveRequest.simulateEmailFailures());
        }

        long startedAt = System.nanoTime();
        AgentToolResult toolResult;
        try {
            // T2 execution always passes through AgentToolRegistry -> PhaseFourApprovalGate -> verifyAndConsumeT2.
            toolResult = agentToolRegistry.execute(toolName, context, args);
        } catch (ApprovalRequiredException approvalRequiredException) {
            throw approvalRequiredException;
        } catch (RuntimeException runtimeException) {
            long failedDurationMs = java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
            // If a T2 tool failed after verifyAndConsumeT2 consumed the token, never leave status at APPROVED.
            ActionExecutionResponse recovered = transactionTemplate.execute(status ->
                    markPostTokenFailureIfApplicable(resolvedActionId, traceRunId, toolName, runtimeException, failedDurationMs));
            if (recovered != null) {
                return recovered;
            }
            throw runtimeException;
        } catch (Exception exception) {
            long failedDurationMs = java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
            transactionTemplate.execute(status ->
                    markPostTokenFailureIfApplicable(resolvedActionId, traceRunId, toolName, exception, failedDurationMs));
            throw new IllegalStateException("Action execution failed", exception);
        }
        long durationMs = java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);

        return transactionTemplate.execute(status ->
                finalizeExecutionOutcome(resolvedActionId, traceRunId, toolName, toolResult, durationMs));
    }

    private Action lockAndValidateExecutable(Long actionId) {
        Action action = actionRepository.findWithLockById(actionId)
                .or(() -> actionRepository.findWithProjectById(actionId))
                .orElseThrow(() -> new ResourceNotFoundException("Action not found: " + actionId));
        if (action.getStatus() == ActionStatus.EXECUTED) {
            throw new ConflictException("Action has already been executed");
        }
        if (action.getStatus() == ActionStatus.REJECTED) {
            throw new InvalidRequestException("Rejected actions cannot be executed");
        }
        return action;
    }

    private ActionExecutionResponse markPostTokenFailureIfApplicable(
            Long actionId,
            UUID traceRunId,
            String toolName,
            Throwable failure,
            long durationMs) {
        Action locked = actionRepository.findWithLockById(actionId).orElse(null);
        if (locked == null || locked.getTier() != ActionTier.T2
                || locked.getStatus() != ActionStatus.APPROVED
                || locked.getApprovalTokenId() != null) {
            return null;
        }
        String message = failure.getMessage() != null && !failure.getMessage().isBlank()
                ? failure.getMessage()
                : "T2 action execution failed after approval token consumption";
        locked.setStatus(ActionStatus.FAILED);
        locked.setErrorMessage(message);
        actionRepository.save(locked);

        TraceStep step = persistActionTraceStep(locked, traceRunId, toolName, message, durationMs);
        runEventPublisher.publish(toTraceResponse(step));
        return new ActionExecutionResponse(
                actionMapper.toResponse(locked),
                false,
                null,
                null,
                null,
                null,
                null,
                List.of(),
                null,
                message,
                AuditDisclaimer.ESTIMATE_ONLY);
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] renderChangeOrderPdf(Long actionId) {
        Action action = actionRepository.findWithProjectById(actionId)
                .orElseThrow(() -> new ResourceNotFoundException("Action not found: " + actionId));
        if (action.getType() != ActionType.DRAFT_CHANGE_ORDER
                && action.getType() != ActionType.FINALIZE_CHANGE_ORDER) {
            throw new InvalidRequestException("PDF rendering is only supported for change-order actions");
        }
        boolean finalized = action.getType() == ActionType.FINALIZE_CHANGE_ORDER
                && action.getStatus() == ActionStatus.EXECUTED;
        return changeOrderPdfGenerator.generate(action, finalized);
    }

    private ActionExecutionResponse finalizeExecutionOutcome(
            Long actionId,
            UUID traceRunId,
            String toolName,
            AgentToolResult toolResult,
            long durationMs) {
        Action action = actionRepository.findWithLockById(actionId)
                .orElseThrow(() -> new ResourceNotFoundException("Action not found: " + actionId));
        Map<String, Object> data = toolResult.data();

        boolean executed = !Boolean.FALSE.equals(data.get("executed")) && !Boolean.FALSE.equals(data.get("sent"));
        if (action.getType() == ActionType.SEND_EMAIL) {
            executed = Boolean.TRUE.equals(data.get("sent"));
        }

        String fallbackChannel = data.get("fallbackChannel") instanceof String s ? s : null;
        String waMeUrl = data.get("waMeUrl") instanceof String s ? s : null;
        String copyPasteText = data.get("copyPasteText") instanceof String s ? s : null;
        Integer attempts = data.get("attempts") instanceof Number n ? n.intValue() : null;
        LocalDate updatedDeadline = data.get("updatedDeadline") instanceof LocalDate d ? d : null;
        @SuppressWarnings("unchecked")
        List<ReminderResponse> reminders = data.get("rescheduledReminders") instanceof List<?> list
                ? (List<ReminderResponse>) list
                : List.of();
        Integer pdfSizeBytes = data.get("pdfSizeBytes") instanceof Number n ? n.intValue() : null;
        String errorMessage = data.get("errorMessage") instanceof String s ? s : null;

        action.setStatus(executed ? ActionStatus.EXECUTED : ActionStatus.FAILED);
        action.setWaMeUrl(waMeUrl);
        action.setErrorMessage(errorMessage);
        actionRepository.save(action);

        if (executed && action.getType() == ActionType.FINALIZE_CHANGE_ORDER) {
            Finding finding = action.getFinding();
            finding.setStatus(FindingStatus.RESOLVED);
            findingRepository.save(finding);
        }

        TraceStep step = persistActionTraceStep(action, traceRunId, toolName, toolResult.summary(), durationMs);
        runEventPublisher.publish(toTraceResponse(step));

        return new ActionExecutionResponse(
                actionMapper.toResponse(action),
                executed,
                fallbackChannel,
                waMeUrl,
                copyPasteText,
                attempts,
                updatedDeadline,
                reminders,
                pdfSizeBytes,
                errorMessage,
                AuditDisclaimer.ESTIMATE_ONLY);
    }

    private TraceStep persistActionTraceStep(
            Action action,
            UUID traceRunId,
            String toolName,
            String resultSummary,
            long durationMs) {
        Integer remainingBudget = null;
        int nextSequence;
        if (agentRunRepository != null) {
            AgentRun lockedRun = agentRunRepository.findWithLockById(traceRunId).orElse(null);
            if (lockedRun != null) {
                int maxSeq = traceStepRepository.findMaxSequenceNoByRunId(traceRunId);
                nextSequence = Math.max(lockedRun.getTotalStepCount(), maxSeq) + 1;
                int maxBudget = lockedRun.getMaxBudget() != null ? lockedRun.getMaxBudget() : 25;
                int usedBudget = lockedRun.getUsedBudget() != null ? lockedRun.getUsedBudget() : 0;
                remainingBudget = Math.max(0, maxBudget - usedBudget);
            } else {
                nextSequence = traceStepRepository.findMaxSequenceNoByRunId(traceRunId) + 1;
            }
        } else {
            nextSequence = traceStepRepository.findMaxSequenceNoByRunId(traceRunId) + 1;
        }
        return traceStepRepository.save(TraceStep.builder()
                .runId(traceRunId)
                .project(action.getFinding().getProject())
                .phase(TracePhase.IMPACT_AND_ACTION)
                .sequenceNo(nextSequence)
                .tool(toolName)
                .args("{\"actionId\":" + action.getId() + "}")
                .resultSummary(resultSummary)
                .reasoning("Executed action #" + action.getId() + " (" + action.getTier().name() + ")")
                .durationMs(durationMs)
                .remainingBudget(remainingBudget)
                .build());
    }

    private TraceStepResponse toTraceResponse(TraceStep step) {
        return new TraceStepResponse(
                step.getId(),
                step.getRunId(),
                step.getPhase(),
                step.getSequenceNo(),
                step.getTool(),
                step.getArgs(),
                step.getResultSummary(),
                step.getReasoning(),
                step.getDurationMs(),
                step.getRemainingBudget());
    }

    private Action buildDraftAction(Finding finding, ActionType type, String draftContent) {
        return Action.builder()
                .finding(finding)
                .type(type)
                .draftContent(draftContent)
                .tier(tierFor(type))
                .status(ActionStatus.DRAFT)
                .payloadHash(PayloadHashCalculator.sha256(draftContent))
                .build();
    }

    private ActionTier tierFor(ActionType type) {
        return switch (type) {
            case SEND_EMAIL, FINALIZE_CHANGE_ORDER -> ActionTier.T2;
            case DRAFT_CHANGE_ORDER, DRAFT_MESSAGE, SCHEDULE_REMINDER, UPDATE_LEDGER -> ActionTier.T1;
        };
    }

    private String toolNameFor(ActionType type) {
        return switch (type) {
            case DRAFT_CHANGE_ORDER -> "draft_change_order";
            case DRAFT_MESSAGE -> "draft_message";
            case SCHEDULE_REMINDER -> "schedule_reminder";
            case UPDATE_LEDGER -> "update_ledger";
            case SEND_EMAIL -> "send_email";
            case FINALIZE_CHANGE_ORDER -> "finalize_change_order";
        };
    }

    private Finding requireFinding(Long projectId, Long findingId) {
        if (!projectRepository.existsById(projectId)) {
            throw new ResourceNotFoundException("Project not found: " + projectId);
        }
        return findingRepository.findByIdAndProjectId(findingId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Finding not found: " + findingId));
    }

    private Action requireAction(Long actionId) {
        return actionRepository.findById(actionId)
                .orElseThrow(() -> new ResourceNotFoundException("Action not found: " + actionId));
    }
}
