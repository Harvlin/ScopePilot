package com.scopepilot.backend;

import com.scopepilot.backend.domain.entities.AgentRun;
import com.scopepilot.backend.domain.entities.Project;
import com.scopepilot.backend.domain.entities.TraceStep;
import com.scopepilot.backend.domain.enums.AgentRunStatus;
import com.scopepilot.backend.domain.enums.TracePhase;
import com.scopepilot.backend.exceptions.InvalidRequestException;
import com.scopepilot.backend.mappers.AgentRunMapper;
import com.scopepilot.backend.mappers.TraceStepMapper;
import com.scopepilot.backend.repositories.AgentRunRepository;
import com.scopepilot.backend.repositories.ProjectRepository;
import com.scopepilot.backend.repositories.TraceStepRepository;
import com.scopepilot.backend.services.impl.AgentRunServiceImpl;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AgentRunStepCapTest {

    @Test
    void refusesSeventhStepInOnePhase() {
        UUID runId = UUID.randomUUID();
        AgentRun run = AgentRun.builder()
                .id(runId)
                .project(Project.builder().id(3L).build())
                .status(AgentRunStatus.RUNNING)
                .investigationStepCount(0)
                .actionStepCount(0)
                .totalStepCount(0)
                .build();
        AgentRunRepository runs = mock(AgentRunRepository.class);
        TraceStepRepository steps = mock(TraceStepRepository.class);
        AtomicLong ids = new AtomicLong(1);
        when(runs.findById(runId)).thenReturn(Optional.of(run));
        when(steps.save(any(TraceStep.class))).thenAnswer(invocation -> {
            TraceStep step = invocation.getArgument(0);
            step.setId(ids.getAndIncrement());
            return step;
        });
        TraceStepMapper stepMapper = mock(TraceStepMapper.class);
        when(stepMapper.toResponse(any(TraceStep.class))).thenAnswer(invocation -> null);
        var service = new AgentRunServiceImpl(
                mock(ProjectRepository.class),
                runs,
                steps,
                mock(AgentRunMapper.class),
                stepMapper,
                new ObjectMapper());

        for (int index = 0; index < 6; index++) {
            service.persistStep(runId, TracePhase.INVESTIGATION, "read_chat_window",
                    "{}", "Read", "Plan", 1);
        }

        assertThatThrownBy(() -> service.persistStep(
                runId, TracePhase.INVESTIGATION, "read_chat_window", "{}", "Read", "Plan", 1))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("step cap");
    }
}
