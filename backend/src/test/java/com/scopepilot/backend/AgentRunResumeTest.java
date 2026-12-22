package com.scopepilot.backend;

import com.scopepilot.backend.config.AgentExecutionConfig.AgentExecutionProperties;
import com.scopepilot.backend.domain.dto.AgentRunResumeRequest;
import com.scopepilot.backend.domain.dto.AgentRunResponse;
import com.scopepilot.backend.domain.dto.AgentRunStartRequest;
import com.scopepilot.backend.domain.dto.TraceStepResponse;
import com.scopepilot.backend.domain.entities.AgentRun;
import com.scopepilot.backend.domain.entities.Project;
import com.scopepilot.backend.domain.enums.AgentRunStatus;
import com.scopepilot.backend.domain.enums.MessageTone;
import com.scopepilot.backend.domain.enums.ResolvedStrategy;
import com.scopepilot.backend.domain.enums.TracePhase;
import com.scopepilot.backend.exceptions.InvalidRequestException;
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
import com.scopepilot.backend.services.impl.RunEventPublisher;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AgentRunResumeTest {

    @Test
    void preparesResumeOnlyForWaitingForUserRuns() throws Exception {
        UUID runId = UUID.randomUUID();
        ObjectMapper mapper = new ObjectMapper();
        String inputJson = mapper.writeValueAsString(new AgentRunStartRequest("Check scope", null, null, null));
        AgentRun run = AgentRun.builder()
                .id(runId)
                .project(Project.builder().id(1L).build())
                .goal("Check scope")
                .inputPayload(inputJson)
                .status(AgentRunStatus.COMPLETED)
                .investigationStepCount(3)
                .actionStepCount(0)
                .totalStepCount(3)
                .build();

        AgentRunRepository runRepo = mock(AgentRunRepository.class);
        when(runRepo.findById(runId)).thenReturn(Optional.of(run));
        when(runRepo.save(any(AgentRun.class))).thenAnswer(inv -> inv.getArgument(0));

        AgentRunServiceImpl service = new AgentRunServiceImpl(
                mock(ProjectRepository.class), runRepo, mock(TraceStepRepository.class),
                new AgentRunMapperImpl(), new TraceStepMapperImpl(), mapper);

        var resumeReq = new AgentRunResumeRequest("Max 2 revisions", ResolvedStrategy.POLITELY_RESET,
                MessageTone.WARM, List.of("Minor UI revision"));
        assertThatThrownBy(() -> service.prepareResume(runId, resumeReq))
                .isInstanceOf(InvalidRequestException.class);

        run.setStatus(AgentRunStatus.WAITING_FOR_USER);
        var resumed = service.prepareResume(runId, resumeReq);
        assertThat(resumed.run().status()).isEqualTo(AgentRunStatus.RUNNING);
        assertThat(resumed.originalRequest().goal()).isEqualTo("Check scope");
    }

    @Test
    void resumeContinuesFromPersistedCountsThroughActionPhase() throws Exception {
        UUID runId = UUID.randomUUID();
        AgentRunService runService = mock(AgentRunService.class);
        AgentToolRegistry registry = mock(AgentToolRegistry.class);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            when(runService.getRun(runId)).thenReturn(new AgentRunResponse(
                    runId, 1L, "Check scope", AgentRunStatus.RUNNING, TracePhase.INVESTIGATION,
                    3, 0, 3, LocalDateTime.now(), LocalDateTime.now(), null, "Estimate only, not legal advice."));
            when(registry.execute(anyString(), any(), anyMap())).thenReturn(
                    new AgentToolResult("OK", Map.of("estimatedHours", 2)));
            when(runService.persistStep(eq(runId), any(), anyString(), anyString(), anyString(), anyString(), anyLong()))
                    .thenReturn(new TraceStepResponse(
                            4L, runId, TracePhase.ACTION, 4, "draft_change_order", "{}", "OK", "Plan", 1L));

            var loop = new AgentLoopService(
                    runService, registry, new RunEventPublisher(), executor,
                    new AgentExecutionProperties(1000), new ObjectMapper());

            loop.resume(
                    runId,
                    1L,
                    new AgentRunStartRequest("Check scope", null, null, null),
                    new AgentRunResumeRequest("Max 2 revisions", ResolvedStrategy.POLITELY_RESET,
                            MessageTone.WARM, List.of("Minor UI revision")));

            verify(registry).execute(eq("estimate_impacts_batch"), any(), anyMap());
            verify(registry).execute(eq("draft_change_order"), any(), anyMap());
            verify(registry).execute(eq("draft_message"), any(), anyMap());
            verify(runService).updateStatus(runId, AgentRunStatus.COMPLETED, null, null);
        } finally {
            executor.shutdownNow();
        }
    }
}
