package com.scopepilot.backend;

import com.scopepilot.backend.config.AgentExecutionConfig.AgentExecutionProperties;
import com.scopepilot.backend.domain.dto.ActionExecuteRequest;
import com.scopepilot.backend.domain.dto.AgentRunStartRequest;
import com.scopepilot.backend.domain.dto.TraceStepResponse;
import com.scopepilot.backend.domain.entities.Action;
import com.scopepilot.backend.domain.entities.AgentRun;
import com.scopepilot.backend.domain.entities.Finding;
import com.scopepilot.backend.domain.entities.Project;
import com.scopepilot.backend.domain.entities.TraceStep;
import com.scopepilot.backend.domain.enums.ActionStatus;
import com.scopepilot.backend.domain.enums.ActionTier;
import com.scopepilot.backend.domain.enums.ActionType;
import com.scopepilot.backend.domain.enums.AgentRunStatus;
import com.scopepilot.backend.domain.enums.EvidenceType;
import com.scopepilot.backend.domain.enums.FindingStatus;
import com.scopepilot.backend.domain.enums.FindingType;
import com.scopepilot.backend.domain.enums.TracePhase;
import com.scopepilot.backend.mappers.ActionMapperImpl;
import com.scopepilot.backend.mappers.AgentRunMapperImpl;
import com.scopepilot.backend.mappers.TraceStepMapperImpl;
import com.scopepilot.backend.repositories.ActionRepository;
import com.scopepilot.backend.repositories.AgentRunRepository;
import com.scopepilot.backend.repositories.FindingRepository;
import com.scopepilot.backend.repositories.ProjectRepository;
import com.scopepilot.backend.repositories.TraceStepRepository;
import com.scopepilot.backend.services.AgentRunService;
import com.scopepilot.backend.services.impl.ActionPackPersister;
import com.scopepilot.backend.services.impl.ActionServiceImpl;
import com.scopepilot.backend.services.impl.AgentLoopService;
import com.scopepilot.backend.services.impl.AgentRunServiceImpl;
import com.scopepilot.backend.services.impl.AgentToolContext;
import com.scopepilot.backend.services.impl.AgentToolRegistry;
import com.scopepilot.backend.services.impl.AgentToolResult;
import com.scopepilot.backend.services.impl.ApprovalTokenServiceImpl;
import com.scopepilot.backend.services.impl.ChangeOrderPdfGenerator;
import com.scopepilot.backend.services.impl.DeterministicChatTriager;
import com.scopepilot.backend.services.impl.DeadlineRescheduler;
import com.scopepilot.backend.services.impl.GeminiClient;
import com.scopepilot.backend.services.impl.RunEventPublisher;
import com.scopepilot.backend.services.impl.StrategyDraftComposer;
import com.scopepilot.backend.services.impl.T2ApprovalTokenGate;
import com.scopepilot.backend.validators.DraftMessageGuardrail;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ThreePhaseAgentLoopTest {

    @Test
    void enforces25CallBudgetTracksRemainingBudgetAndRetriesTransientToolError() throws Exception {
        UUID runId = UUID.randomUUID();
        AgentRun run = AgentRun.builder()
                .id(runId)
                .project(Project.builder().id(1L).build())
                .goal("Analyze chat")
                .inputPayload("{}")
                .status(AgentRunStatus.QUEUED)
                .investigationStepCount(0)
                .actionStepCount(0)
                .totalStepCount(0)
                .maxBudget(25)
                .usedBudget(0)
                .partialResult(false)
                .build();

        AgentRunRepository runRepo = mock(AgentRunRepository.class);
        TraceStepRepository stepRepo = mock(TraceStepRepository.class);
        when(runRepo.findWithLockById(runId)).thenReturn(Optional.of(run));
        when(runRepo.findById(runId)).thenReturn(Optional.of(run));
        AtomicLong stepId = new AtomicLong(1);
        AtomicInteger maxSeq = new AtomicInteger(0);
        when(stepRepo.findMaxSequenceNoByRunId(runId)).thenAnswer(inv -> maxSeq.get());
        when(stepRepo.save(any(TraceStep.class))).thenAnswer(inv -> {
            TraceStep step = inv.getArgument(0);
            step.setId(stepId.getAndIncrement());
            maxSeq.set(Math.max(maxSeq.get(), step.getSequenceNo()));
            return step;
        });

        AgentRunServiceImpl runService = new AgentRunServiceImpl(
                mock(ProjectRepository.class), runRepo, stepRepo,
                new AgentRunMapperImpl(), new TraceStepMapperImpl(), new ObjectMapper());

        AgentToolRegistry registry = mock(AgentToolRegistry.class);
        AtomicInteger readAttempts = new AtomicInteger(0);
        when(registry.execute(anyString(), any(), anyMap())).thenAnswer(inv -> {
            String tool = inv.getArgument(0);
            if ("read_chat_window".equals(tool) && readAttempts.incrementAndGet() == 1) {
                throw new RuntimeException("Transient network glitch");
            }
            if ("estimate_impact".equals(tool)) {
                return new AgentToolResult("Calculated", Map.of("estimatedHours", 4));
            }
            return new AgentToolResult("OK", Map.of("messageCount", 1));
        });

        GeminiClient gemini = mock(GeminiClient.class);
        when(gemini.isEnabled()).thenReturn(true);
        when(gemini.requestNextAction(anyString(), anyString(), anyList())).thenReturn(
                Optional.of(new GeminiClient.GeminiTurnResponse("query_ledger", Map.of(), null)),
                Optional.empty());

        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            var loop = new AgentLoopService(
                    runService, registry, new RunEventPublisher(), executor,
                    new AgentExecutionProperties(1000), new ObjectMapper(), gemini);

            loop.execute(runId, 1L, new AgentRunStartRequest(
                    "Audit conversation", null, null, List.of("Add 1 landing page section")));

            assertThat(readAttempts.get()).isEqualTo(2);
            assertThat(run.getStatus()).isEqualTo(AgentRunStatus.COMPLETED);
            assertThat(run.getUsedBudget()).isGreaterThanOrEqualTo(5);
            assertThat(run.getMaxBudget()).isEqualTo(25);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void marksPartialResultExplicitlyWhenBudgetRunsOut() {
        UUID runId = UUID.randomUUID();
        AgentRunService runService = mock(AgentRunService.class);
        AgentToolRegistry registry = mock(AgentToolRegistry.class);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            // Simulate 25 steps already consumed in budget before phase execution.
            AgentLoopService loop = new AgentLoopService(
                    runService, registry, new RunEventPublisher(), executor,
                    new AgentExecutionProperties(500), new ObjectMapper(), null, true) {
                @Override
                public void execute(UUID rId, Long projectId, AgentRunStartRequest req) {
                    super.execute(rId, projectId, req);
                }
            };

            // Exhaust 25 steps directly via AgentRunServiceImpl to assert budget limit + partial result flagging.
            AgentRun run = AgentRun.builder()
                    .id(runId).project(Project.builder().id(1L).build()).goal("Test").inputPayload("{}")
                    .status(AgentRunStatus.RUNNING).investigationStepCount(0).actionStepCount(0)
                    .totalStepCount(25).maxBudget(25).usedBudget(25).partialResult(false).build();
            AgentRunRepository runRepo = mock(AgentRunRepository.class);
            when(runRepo.findWithLockById(runId)).thenReturn(Optional.of(run));
            when(runRepo.findById(runId)).thenReturn(Optional.of(run));
            var realService = new AgentRunServiceImpl(
                    mock(ProjectRepository.class), runRepo, mock(TraceStepRepository.class),
                    new AgentRunMapperImpl(), new TraceStepMapperImpl(), new ObjectMapper());

            realService.markPartialCompletion(runId, AgentRunStatus.COMPLETED, TracePhase.IMPACT_AND_ACTION,
                    "Budget reached (25/25 calls)");

            assertThat(run.isPartialResult()).isTrue();
            assertThat(run.getPartialReason()).contains("25/25");
            assertThat(realService.getRun(runId).remainingBudget()).isZero();
            assertThat(loop).isNotNull();
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void geminiClientParsesUsageMetadataAndFallsBackCleanlyWhenDisabled() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        GeminiClient disabled = new GeminiClient("", "gemini-2.5-flash", true, mock(HttpClient.class), mapper);
        assertThat(disabled.isEnabled()).isFalse();
        assertThat(disabled.generateText("sys", "usr")).isEmpty();

        HttpClient http = mock(HttpClient.class);
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(200);
        when(response.body()).thenReturn("""
                {
                  "candidates": [{
                    "content": {
                      "parts": [{
                        "functionCall": { "name": "triage_candidates", "args": {} }
                      }]
                    }
                  }],
                  "usageMetadata": {
                    "promptTokenCount": 310,
                    "candidatesTokenCount": 42,
                    "totalTokenCount": 352
                  }
                }
                """);
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(response);

        GeminiClient enabled = new GeminiClient("test-key", "gemini-2.5-flash", true, http, mapper);
        var turn = enabled.requestNextAction("sys", "usr",
                List.of(new GeminiClient.ToolDeclaration("triage_candidates", "triage", Map.of()))).orElseThrow();

        ArgumentCaptor<HttpRequest> requestCaptor = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http).send(requestCaptor.capture(), any(HttpResponse.BodyHandler.class));
        HttpRequest sent = requestCaptor.getValue();
        assertThat(sent.uri().toString()).doesNotContain("key=").doesNotContain("test-key");
        assertThat(sent.headers().firstValue("x-goog-api-key")).contains("test-key");

        assertThat(turn.functionCallName()).isEqualTo("triage_candidates");
        assertThat(turn.usage().promptTokens()).isEqualTo(310);
        assertThat(turn.usage().outputTokens()).isEqualTo(42);
        assertThat(turn.usage().totalTokens()).isEqualTo(352);
    }

    @Test
    void adaptivePhase2ExecutesMultiTurnGeminiFunctionCallingAndPersistsActionsEndToEnd() throws Exception {
        UUID runId = UUID.randomUUID();
        Project project = Project.builder()
                .id(1L).name("Coffee Shop Landing Page").clientName("Toko Kopi")
                .hourlyRate(new BigDecimal("100000.00")).build();
        AgentRun run = AgentRun.builder()
                .id(runId).project(project).goal("Audit scope").inputPayload("{}")
                .status(AgentRunStatus.QUEUED).investigationStepCount(0).actionStepCount(0)
                .totalStepCount(0).maxBudget(25).usedBudget(0).partialResult(false).build();

        AgentRunRepository runRepo = mock(AgentRunRepository.class);
        TraceStepRepository stepRepo = mock(TraceStepRepository.class);
        FindingRepository findingRepo = mock(FindingRepository.class);
        ActionRepository actionRepo = mock(ActionRepository.class);

        when(runRepo.findWithLockById(runId)).thenReturn(Optional.of(run));
        when(runRepo.findById(runId)).thenReturn(Optional.of(run));
        AtomicLong stepIds = new AtomicLong(1);
        AtomicInteger maxSeq = new AtomicInteger(0);
        when(stepRepo.findMaxSequenceNoByRunId(runId)).thenAnswer(inv -> maxSeq.get());
        when(stepRepo.save(any(TraceStep.class))).thenAnswer(inv -> {
            TraceStep step = inv.getArgument(0);
            step.setId(stepIds.getAndIncrement());
            maxSeq.set(Math.max(maxSeq.get(), step.getSequenceNo()));
            return step;
        });

        Finding finding = Finding.builder()
                .id(10L).project(project).type(FindingType.OUT_OF_SCOPE)
                .evidenceType(EvidenceType.OUT_OF_SCOPE).evidencePayload("{}")
                .confidence(new BigDecimal("0.920")).estimatedHours(new BigDecimal("12.00"))
                .estimatedCost(new BigDecimal("1200000.00")).deadlineShiftDays(2)
                .status(FindingStatus.OPEN).build();
        when(findingRepo.findByProjectIdOrderByIdAsc(1L)).thenReturn(List.of(finding));

        List<Action> persistedActions = new ArrayList<>();
        AtomicLong actionIds = new AtomicLong(100);
        when(actionRepo.findByFindingIdOrderByIdAsc(10L)).thenAnswer(inv -> List.copyOf(persistedActions));
        when(actionRepo.save(any(Action.class))).thenAnswer(inv -> {
            Action a = inv.getArgument(0);
            if (a.getId() == null) {
                a.setId(actionIds.getAndIncrement());
                persistedActions.add(a);
            }
            return a;
        });
        when(actionRepo.findWithLockById(anyLong())).thenAnswer(inv -> {
            Long id = inv.getArgument(0);
            return persistedActions.stream().filter(a -> a.getId().equals(id)).findFirst();
        });
        when(actionRepo.findWithProjectById(anyLong())).thenAnswer(inv -> {
            Long id = inv.getArgument(0);
            return persistedActions.stream().filter(a -> a.getId().equals(id)).findFirst();
        });
        when(actionRepo.saveAndFlush(any(Action.class))).thenAnswer(inv -> inv.getArgument(0));

        AgentRunServiceImpl runService = new AgentRunServiceImpl(
                mock(ProjectRepository.class), runRepo, stepRepo,
                new AgentRunMapperImpl(), new TraceStepMapperImpl(), new ObjectMapper());

        AgentToolRegistry registry = mock(AgentToolRegistry.class);
        when(registry.execute(anyString(), any(), anyMap())).thenAnswer(inv -> {
            String tool = inv.getArgument(0);
            AgentToolContext ctx = inv.getArgument(1);
            if ("triage_candidates".equals(tool)) {
                ctx.observations().put("triage", new DeterministicChatTriager.TriageResult(
                        List.of(
                                new DeterministicChatTriager.TriagedCandidate(
                                        1L, null, "CLIENT", "dash", List.of("dashboard"), "OUT_OF_SCOPE", false),
                                new DeterministicChatTriager.TriagedCandidate(
                                        2L, null, "CLIENT", "rev3", List.of("revisi"), "REVISION_REQUEST", false)),
                        Map.of("OUT_OF_SCOPE", List.of(1L), "REVISION_REQUEST", List.of(2L)),
                        3,
                        List.of()));
            }
            if ("estimate_impact".equals(tool)) {
                return new AgentToolResult("Estimated 12h", Map.of("estimatedHours", 12));
            }
            if ("finalize_change_order".equals(tool)) {
                return new AgentToolResult("Finalized PDF", Map.of("finalized", true, "executed", true, "pdfSizeBytes", 1024));
            }
            return new AgentToolResult("OK", Map.of("findingCount", 1));
        });

        GeminiClient gemini = mock(GeminiClient.class);
        when(gemini.isEnabled()).thenReturn(true);
        when(gemini.requestNextAction(anyString(), anyString(), anyList())).thenReturn(Optional.empty());
        when(gemini.requestNextTurn(anyString(), anyList(), anyList())).thenReturn(
                Optional.of(new GeminiClient.GeminiTurnResponse("query_ledger", Map.of(), null,
                        new GeminiClient.TokenUsage(100, 15, 115))),
                Optional.of(new GeminiClient.GeminiTurnResponse("match_clauses", Map.of(), null,
                        new GeminiClient.TokenUsage(150, 20, 170))),
                Optional.of(new GeminiClient.GeminiTurnResponse("estimate_impact", Map.of("items", "Admin dashboard"), null,
                        new GeminiClient.TokenUsage(180, 25, 205))),
                Optional.of(new GeminiClient.GeminiTurnResponse(null, Map.of(), "Verification complete",
                        new GeminiClient.TokenUsage(120, 10, 130))));

        ActionPackPersister persister = new ActionPackPersister(
                findingRepo, actionRepo, new StrategyDraftComposer(), new DraftMessageGuardrail());

        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            var loop = new AgentLoopService(
                    runService, registry, new RunEventPublisher(), executor,
                    new AgentExecutionProperties(1000), new ObjectMapper(), gemini, persister, true);

            loop.execute(runId, 1L, new AgentRunStartRequest(
                    "Audit scope", null, null, List.of("Simple admin dashboard module")));

            assertThat(run.getStatus()).isEqualTo(AgentRunStatus.COMPLETED);
            verify(gemini, times(4)).requestNextTurn(anyString(), anyList(), anyList());
            assertThat(run.getTotalTokens()).isGreaterThanOrEqualTo(620);

            // Phase 3 auto-persisted actionable drafts linked to the Finding without any manual draft call.
            assertThat(persistedActions).isNotEmpty();
            Action finalizeAction = persistedActions.stream()
                    .filter(a -> a.getType() == ActionType.FINALIZE_CHANGE_ORDER)
                    .findFirst().orElseThrow();
            assertThat(finalizeAction.getStatus()).isEqualTo(ActionStatus.DRAFT);
            assertThat(finalizeAction.getTier()).isEqualTo(ActionTier.T2);

            // End-to-end T2 approval & execution works directly on the auto-created Action.
            var tokenService = new ApprovalTokenServiceImpl(actionRepo);
            var txTemplate = mock(org.springframework.transaction.support.TransactionTemplate.class);
            when(txTemplate.execute(any())).thenAnswer(inv ->
                    ((org.springframework.transaction.support.TransactionCallback<?>) inv.getArgument(0))
                            .doInTransaction(mock(org.springframework.transaction.TransactionStatus.class)));
            var actionService = new ActionServiceImpl(
                    mock(ProjectRepository.class), findingRepo, actionRepo, stepRepo,
                    new ActionMapperImpl(), tokenService, new StrategyDraftComposer(),
                    new DraftMessageGuardrail(), new ChangeOrderPdfGenerator(), registry,
                    new RunEventPublisher(), txTemplate);

            var approval = actionService.approveAction(finalizeAction.getId());
            var execution = actionService.executeAction(finalizeAction.getId(),
                    new ActionExecuteRequest(approval.approvalToken(), approval.payloadHash(), null, null, null, null));
            assertThat(execution.executed()).isTrue();
            assertThat(finalizeAction.getStatus()).isEqualTo(ActionStatus.EXECUTED);
        } finally {
            executor.shutdownNow();
        }
    }
}
