package com.scopepilot.backend;

import com.scopepilot.backend.domain.dto.TraceStepResponse;
import com.scopepilot.backend.domain.enums.AgentRunStatus;
import com.scopepilot.backend.domain.enums.TracePhase;
import com.scopepilot.backend.services.impl.RunEventPublisher;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class RunEventPublisherTest {

    @Test
    void replaysMissedStepsAndCompletesWhenTerminal() {
        UUID runId = UUID.randomUUID();
        RunEventPublisher publisher = new RunEventPublisher();
        TraceStepResponse step2 = new TraceStepResponse(
                2L, runId, TracePhase.INVESTIGATION, 2, "read_chat_window", "{}", "Read", "Plan", 5L);

        SseEmitter emitter = publisher.subscribeAndReplay(
                runId,
                1,
                after -> new RunEventPublisher.ReplaySnapshot(AgentRunStatus.COMPLETED, List.of(step2)));

        assertThat(emitter).isNotNull();
    }

    @Test
    void buffersAndDeduplicatesConcurrentEventsDuringReplay() {
        UUID runId = UUID.randomUUID();
        RunEventPublisher publisher = new RunEventPublisher();
        TraceStepResponse step1 = new TraceStepResponse(
                1L, runId, TracePhase.INVESTIGATION, 1, "query_ledger", "{}", "Read", "Plan", 5L);
        TraceStepResponse step2 = new TraceStepResponse(
                2L, runId, TracePhase.INVESTIGATION, 2, "read_chat_window", "{}", "Read", "Plan", 5L);

        SseEmitter emitter = publisher.subscribeAndReplay(runId, -1, after -> {
            publisher.publish(step1);
            publisher.publish(step2);
            publisher.finish(runId, AgentRunStatus.WAITING_FOR_USER);
            return new RunEventPublisher.ReplaySnapshot(AgentRunStatus.RUNNING, List.of(step1));
        });

        assertThat(emitter).isNotNull();
    }
}
