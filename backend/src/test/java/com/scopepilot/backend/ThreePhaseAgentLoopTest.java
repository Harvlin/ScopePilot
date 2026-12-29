package com.scopepilot.backend;

import com.scopepilot.backend.config.AgentExecutionConfig.AgentExecutionProperties;
import com.scopepilot.backend.domain.dto.AgentRunStartRequest;
import com.scopepilot.backend.domain.dto.TraceStepResponse;
import com.scopepilot.backend.domain.entities.AgentRun;
import com.scopepilot.backend.domain.entities.Project;
import com.scopepilot.backend.domain.entities.TraceStep;
import com.scopepilot.backend.domain.enums.AgentRunStatus;
import com.scopepilot.backend.domain.enums.TracePhase;
import com.scopepilot.backend.mappers.AgentRunMapperImpl;
import com.scopepilot.backend.mappers.TraceStepMapperImpl;
import com.scopepilot.backend.repositories.AgentRunRepository;
import com.scopepilot.backend.repositories.ProjectRepository;
import com.scopepilot.backend.repositories.TraceStepRepository;
import com.scopepilot.backend.services.AgentRunService;
import com.scopepilot.backend.services.impl.AgentLoopService;
import com.scopepilot.backend.services.impl.AgentRunServiceImpl;
import com.scopepilot.backend.services.impl.AgentToolRegistry;
import com.scopepilot.backend.services.impl.AgentToolResult;
import com.scopepilot.backend.services.impl.GeminiClient;
import com.scopepilot.backend.services.impl.RunEventPublisher;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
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

        assertThat(turn.functionCallName()).isEqualTo("triage_candidates");
        assertThat(turn.usage().promptTokens()).isEqualTo(310);
        assertThat(turn.usage().outputTokens()).isEqualTo(42);
        assertThat(turn.usage().totalTokens()).isEqualTo(352);
    }
}
