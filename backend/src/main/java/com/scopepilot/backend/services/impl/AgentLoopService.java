package com.scopepilot.backend.services.impl;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import com.scopepilot.backend.config.AgentExecutionConfig.AgentExecutionProperties;
import com.scopepilot.backend.domain.dto.AgentRunResumeRequest;
import com.scopepilot.backend.domain.dto.AgentRunResponse;
import com.scopepilot.backend.domain.dto.AgentRunStartRequest;
import com.scopepilot.backend.domain.enums.AgentRunStatus;
import com.scopepilot.backend.domain.enums.ResolvedStrategy;
import com.scopepilot.backend.domain.enums.TracePhase;
import com.scopepilot.backend.services.AgentRunService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Slf4j
@Service
public class AgentLoopService {

    private static final int INVESTIGATION_STEP_CAP = 6;
    private static final int ACTION_STEP_CAP = 6;
    private static final int TOTAL_STEP_CAP = 12;
    private static final java.util.Set<String> INCLUDE_RESULT_DATA = java.util.Set.of(
            "ask_user", "estimate_impacts_batch", "extract_agreement",
            "draft_change_order", "draft_message", "schedule_reminder");

    private final AgentRunService agentRunService;
    private final AgentToolRegistry toolRegistry;
    private final RunEventPublisher eventPublisher;
    private final ExecutorService toolExecutor;
    private final AgentExecutionProperties executionProperties;
    private final ObjectMapper objectMapper;

    public AgentLoopService(
            AgentRunService agentRunService,
            AgentToolRegistry toolRegistry,
            RunEventPublisher eventPublisher,
            ExecutorService agentToolExecutor,
            AgentExecutionProperties executionProperties,
            ObjectMapper objectMapper) {
        this.agentRunService = agentRunService;
        this.toolRegistry = toolRegistry;
        this.eventPublisher = eventPublisher;
        this.toolExecutor = agentToolExecutor;
        this.executionProperties = executionProperties;
        this.objectMapper = objectMapper;
    }

    public void execute(UUID runId, Long projectId, AgentRunStartRequest request) {
        AgentToolContext context = new AgentToolContext(runId, projectId, request);
        try {
            agentRunService.updateStatus(runId, AgentRunStatus.RUNNING, TracePhase.INVESTIGATION, null);
            List<String> investigationPlan = investigationPlan(request);
            for (String toolName : investigationPlan) {
                if (!runTool(runId, TracePhase.INVESTIGATION, toolName, context, argumentsFor(toolName, request))) {
                    return;
                }
                if (Boolean.TRUE.equals(context.observations().get("needsUserInput"))) {
                    pauseForUser(runId, context);
                    return;
                }
            }

            agentRunService.updateStatus(runId, AgentRunStatus.RUNNING, TracePhase.ACTION, null);
            for (String toolName : actionPlan(context)) {
                if (!runTool(runId, TracePhase.ACTION, toolName, context, argumentsFor(toolName, request))) {
                    return;
                }
            }
            agentRunService.updateStatus(runId, AgentRunStatus.COMPLETED, null, null);
            eventPublisher.finish(runId, AgentRunStatus.COMPLETED);
        } catch (Exception exception) {
            log.error("Agent run {} failed", runId, exception);
            agentRunService.updateStatus(runId, AgentRunStatus.FAILED, null, safeMessage(exception));
            eventPublisher.finish(runId, AgentRunStatus.FAILED);
        }
    }

    public void resume(
            UUID runId,
            Long projectId,
            AgentRunStartRequest originalRequest,
            AgentRunResumeRequest resumeRequest) {
        List<String> effectiveImpactItems = resumeRequest.impactItems() != null && !resumeRequest.impactItems().isEmpty()
                ? resumeRequest.impactItems()
                : originalRequest.impactItems();
        AgentRunStartRequest effectiveRequest = new AgentRunStartRequest(
                originalRequest.goal(),
                originalRequest.documentText(),
                originalRequest.chatKeyword(),
                effectiveImpactItems);
        AgentToolContext context = new AgentToolContext(runId, projectId, effectiveRequest);
        try {
            AgentRunResponse currentRun = agentRunService.getRun(runId);
            context.observations().put("investigationSteps", currentRun.investigationStepCount());
            context.observations().put("actionSteps", currentRun.actionStepCount());
            context.observations().put("totalSteps", currentRun.totalStepCount());
            context.observations().put("userAnswer", resumeRequest.answer());
            if (resumeRequest.resolvedStrategy() != null) {
                context.observations().put("resolvedStrategy", resumeRequest.resolvedStrategy().name());
            }
            if (resumeRequest.tone() != null) {
                context.observations().put("tone", resumeRequest.tone().name());
            }

            if (effectiveImpactItems != null && !effectiveImpactItems.isEmpty()
                    && currentRun.investigationStepCount() < INVESTIGATION_STEP_CAP) {
                agentRunService.updateStatus(runId, AgentRunStatus.RUNNING, TracePhase.INVESTIGATION, null);
                if (!runTool(runId, TracePhase.INVESTIGATION, "estimate_impacts_batch", context,
                        argumentsFor("estimate_impacts_batch", effectiveRequest))) {
                    return;
                }
                if (Boolean.TRUE.equals(context.observations().get("needsUserInput"))) {
                    pauseForUser(runId, context);
                    return;
                }
            }

            int latestInvestigationSteps = ((Number) context.observations()
                    .getOrDefault("investigationSteps", currentRun.investigationStepCount())).intValue();
            if (latestInvestigationSteps < INVESTIGATION_STEP_CAP
                    && !context.observations().containsKey("ledger")) {
                if (!runTool(runId, TracePhase.INVESTIGATION, "query_ledger", context, Map.of())) {
                    return;
                }
            }

            agentRunService.updateStatus(runId, AgentRunStatus.RUNNING, TracePhase.ACTION, null);
            List<String> resumeActions = resumeActionPlan(context, resumeRequest);
            for (String toolName : resumeActions) {
                Map<String, Object> args = new LinkedHashMap<>(argumentsFor(toolName, effectiveRequest));
                if ("draft_message".equals(toolName)) {
                    if (resumeRequest.tone() != null) {
                        args.put("tone", resumeRequest.tone().name());
                    }
                    if (resumeRequest.resolvedStrategy() != null) {
                        args.put("strategy", resumeRequest.resolvedStrategy().name());
                    }
                }
                if (!runTool(runId, TracePhase.ACTION, toolName, context, args)) {
                    return;
                }
            }
            agentRunService.updateStatus(runId, AgentRunStatus.COMPLETED, null, null);
            eventPublisher.finish(runId, AgentRunStatus.COMPLETED);
        } catch (Exception exception) {
            log.error("Resumed agent run {} failed", runId, exception);
            agentRunService.updateStatus(runId, AgentRunStatus.FAILED, null, safeMessage(exception));
            eventPublisher.finish(runId, AgentRunStatus.FAILED);
        }
    }

    private List<String> resumeActionPlan(AgentToolContext context, AgentRunResumeRequest resumeRequest) {
        List<String> plan = new ArrayList<>(actionPlan(context));
        if (!plan.contains("draft_change_order")
                && resumeRequest.resolvedStrategy() == ResolvedStrategy.POLITELY_RESET) {
            plan.add("draft_change_order");
        }
        if (!plan.contains("draft_message")) {
            plan.add("draft_message");
        }
        return plan;
    }

    private void pauseForUser(UUID runId, AgentToolContext context) {
        Object question = context.observations().get("userQuestion");
        int investigationSteps = ((Number) context.observations().getOrDefault("investigationSteps", 0)).intValue();
        if (question instanceof String text && investigationSteps < INVESTIGATION_STEP_CAP) {
            if (!runTool(runId, TracePhase.INVESTIGATION, "ask_user", context, Map.of("question", text))) {
                return;
            }
        }
        agentRunService.updateStatus(runId, AgentRunStatus.WAITING_FOR_USER, TracePhase.INVESTIGATION, null);
        eventPublisher.finish(runId, AgentRunStatus.WAITING_FOR_USER);
    }

    private boolean runTool(
            UUID runId, TracePhase phase, String toolName, AgentToolContext context, Map<String, Object> arguments) {
        int phaseCap = phase == TracePhase.INVESTIGATION
                ? INVESTIGATION_STEP_CAP
                : ACTION_STEP_CAP;
        int currentPhaseSteps = phase == TracePhase.INVESTIGATION
                ? ((Number) context.observations().getOrDefault("investigationSteps", 0)).intValue()
                : ((Number) context.observations().getOrDefault("actionSteps", 0)).intValue();
        int totalSteps = ((Number) context.observations().getOrDefault("totalSteps", 0)).intValue();
        if (currentPhaseSteps >= phaseCap || totalSteps >= TOTAL_STEP_CAP) {
            String error = "Agent run step cap has been reached";
            agentRunService.updateStatus(runId, AgentRunStatus.FAILED, phase, error);
            eventPublisher.finish(runId, AgentRunStatus.FAILED);
            return false;
        }

        long startedAt = System.nanoTime();
        AgentToolResult result = null;
        String error = null;
        Future<AgentToolResult> future = toolExecutor.submit(
                () -> toolRegistry.execute(toolName, context, arguments));
        try {
            result = future.get(executionProperties.stepTimeoutMs(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException exception) {
            future.cancel(true);
            error = "Tool timed out after " + executionProperties.stepTimeoutMs() + " ms";
        } catch (InterruptedException exception) {
            future.cancel(true);
            Thread.currentThread().interrupt();
            error = "Tool execution was interrupted";
        } catch (ExecutionException exception) {
            error = safeMessage(exception.getCause());
        }

        long durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
        String summary = result == null ? error : stepSummary(toolName, result);
        String reasoning = "Plan: " + planReason(toolName, phase);
        var step = agentRunService.persistStep(
                runId,
                phase,
                toolName,
                compactArguments(arguments),
                summary,
                reasoning,
                durationMs);
        eventPublisher.publish(step);
        context.observations().put("totalSteps", totalSteps + 1);
        context.observations().put(
                phase == TracePhase.INVESTIGATION ? "investigationSteps" : "actionSteps",
                currentPhaseSteps + 1);

        if (error != null) {
            agentRunService.updateStatus(runId, AgentRunStatus.FAILED, phase, error);
            eventPublisher.finish(runId, AgentRunStatus.FAILED);
            return false;
        }
        if (result != null) {
            context.observations().put(toolName, result.data());
            if (result.requiresUserInput() && !"ask_user".equals(toolName)) {
                context.observations().put("needsUserInput", true);
                if (result.userQuestion() != null) {
                    context.observations().put("userQuestion", result.userQuestion());
                }
            }
            if ("ask_user".equals(toolName)) {
                context.observations().put("needsUserInput", true);
            }
        }
        return true;
    }

    private List<String> investigationPlan(AgentRunStartRequest request) {
        List<String> plan = new ArrayList<>();
        if (request.documentText() != null && !request.documentText().isBlank()) {
            plan.add("parse_document");
            plan.add("extract_agreement");
        }
        plan.addAll(List.of("query_ledger", "read_chat_window", "match_clauses_batch", "estimate_impacts_batch"));
        return plan;
    }

    private List<String> actionPlan(AgentToolContext context) {
        List<String> plan = new ArrayList<>();
        Object impactsObject = context.observations().get("impacts");
        if (impactsObject instanceof Map<?, ?> impacts
                && impacts.get("estimatedHours") instanceof Number hours
                && hours.doubleValue() > 0) {
            plan.add("draft_change_order");
        }
        Object messagesObject = context.observations().get("messages");
        if (messagesObject instanceof List<?> messages && !messages.isEmpty()) {
            plan.add("draft_message");
        }
        Object ledgerObject = context.observations().get("ledger");
        if (ledgerObject instanceof Map<?, ?> ledger
                && ledger.get("paymentMilestones") instanceof List<?> milestones
                && milestones.stream().anyMatch(this::isUnpaid)) {
            plan.add("schedule_reminder");
        }
        return plan;
    }

    private boolean isUnpaid(Object value) {
        return value instanceof Map<?, ?> milestone && "UNPAID".equals(milestone.get("status"));
    }

    private Map<String, Object> argumentsFor(String toolName, AgentRunStartRequest request) {
        return switch (toolName) {
            case "parse_document" -> Map.of("documentText", request.documentText());
            case "read_chat_window" -> request.chatKeyword() == null
                    ? Map.of()
                    : Map.of("keyword", request.chatKeyword());
            case "estimate_impacts_batch" -> request.impactItems() == null
                    ? Map.of("items", List.of())
                    : Map.of("items", request.impactItems());
            default -> Map.of();
        };
    }

    private String compactArguments(Map<String, Object> arguments) {
        Map<String, Object> compact = new LinkedHashMap<>();
        arguments.forEach((key, value) -> {
            if (value instanceof String text && isUntrustedField(key)) {
                compact.put(key, Map.of("redacted", true, "length", text.length(), "sha256", sha256(text)));
            } else if (value instanceof List<?> list && isUntrustedField(key)) {
                compact.put(key, Map.of("redacted", true, "itemCount", list.size()));
            } else {
                compact.put(key, value);
            }
        });
        try {
            String serialized = objectMapper.writeValueAsString(compact);
            if (serialized.length() <= 2000) {
                return serialized;
            }
            return objectMapper.writeValueAsString(Map.of(
                    "truncated", true,
                    "length", serialized.length(),
                    "sha256", sha256(serialized)));
        } catch (JacksonException exception) {
            throw new IllegalStateException("Tool arguments could not be serialized", exception);
        }
    }

    private boolean isUntrustedField(String key) {
        String normalized = key.toLowerCase(java.util.Locale.ROOT);
        return normalized.contains("text") || normalized.contains("content")
                || normalized.contains("quote") || normalized.contains("keyword")
                || normalized.contains("question");
    }

    private String compactSummary(String summary) {
        return summary.length() <= 4000 ? summary : summary.substring(0, 4000);
    }

    private String stepSummary(String toolName, AgentToolResult result) {
        String summary = result.summary();
        if (INCLUDE_RESULT_DATA.contains(toolName)) {
            try {
                summary += " " + objectMapper.writeValueAsString(result.data());
            } catch (JacksonException exception) {
                throw new IllegalStateException("Tool result could not be serialized for trace storage", exception);
            }
        }
        return compactSummary(summary);
    }

    private String planReason(String toolName, TracePhase phase) {
        return phase == TracePhase.INVESTIGATION
                ? "Investigate the project's ledger and uploaded conversation using " + toolName + "."
                : "Prepare a reversible, internal follow-up using " + toolName + ".";
    }

    private String safeMessage(Throwable exception) {
        if (exception == null || exception.getMessage() == null || exception.getMessage().isBlank()) {
            return "Tool execution failed";
        }
        return compactSummary(exception.getMessage());
    }

    private String sha256(String value) {
        try {
            return java.util.HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
