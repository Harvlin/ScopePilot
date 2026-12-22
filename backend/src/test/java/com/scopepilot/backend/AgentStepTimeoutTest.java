package com.scopepilot.backend;

import com.scopepilot.backend.config.AgentExecutionConfig.AgentExecutionProperties;
import com.scopepilot.backend.domain.dto.AgentRunStartRequest;
import com.scopepilot.backend.domain.dto.TraceStepResponse;
import com.scopepilot.backend.domain.enums.AgentRunStatus;
import com.scopepilot.backend.domain.enums.TracePhase;
import com.scopepilot.backend.services.AgentRunService;
import com.scopepilot.backend.services.impl.AgentLoopService;
import com.scopepilot.backend.services.impl.AgentToolRegistry;
import com.scopepilot.backend.services.impl.AgentToolResult;
import com.scopepilot.backend.services.impl.RunEventPublisher;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AgentStepTimeoutTest {

    @Test
    void timedOutToolIsPersistedAndRunFails() throws Exception {
        UUID runId = UUID.randomUUID();
        AgentRunService runService = mock(AgentRunService.class);
        AgentToolRegistry registry = mock(AgentToolRegistry.class);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            when(registry.execute(eq("query_ledger"), any(), anyMap())).thenAnswer(invocation -> {
                Thread.sleep(500);
                return new AgentToolResult("Unexpected completion", Map.of());
            });
            when(runService.persistStep(
                    eq(runId), eq(TracePhase.INVESTIGATION), eq("query_ledger"),
                    anyString(), anyString(), anyString(), anyLong()))
                    .thenReturn(new TraceStepResponse(
                            1L, runId, TracePhase.INVESTIGATION, 1,
                            "query_ledger", "{}", "Tool timed out after 25 ms", "Plan", 25L));

            var loop = new AgentLoopService(
                    runService,
                    registry,
                    new RunEventPublisher(),
                    executor,
                    new AgentExecutionProperties(25),
                    new ObjectMapper());

            loop.execute(runId, 7L, new AgentRunStartRequest("Review project", null, null, null));

            verify(runService).persistStep(
                    eq(runId), eq(TracePhase.INVESTIGATION), eq("query_ledger"),
                    anyString(), eq("Tool timed out after 25 ms"), anyString(), anyLong());
            verify(runService).updateStatus(
                    runId, AgentRunStatus.FAILED, TracePhase.INVESTIGATION, "Tool timed out after 25 ms");
        } finally {
            executor.shutdownNow();
        }
    }
}
