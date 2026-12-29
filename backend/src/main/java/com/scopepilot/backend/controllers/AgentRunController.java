package com.scopepilot.backend.controllers;

import com.scopepilot.backend.domain.dto.AgentRunExportResponse;
import com.scopepilot.backend.domain.dto.AgentRunResponse;
import com.scopepilot.backend.domain.dto.AgentRunResumeRequest;
import com.scopepilot.backend.domain.dto.AgentRunStartRequest;
import com.scopepilot.backend.domain.dto.RunStepPollResponse;
import com.scopepilot.backend.services.AgentRunService;
import com.scopepilot.backend.services.impl.AgentRunLauncher;
import com.scopepilot.backend.services.impl.RunEventPublisher;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class AgentRunController {

    private final AgentRunService agentRunService;
    private final AgentRunLauncher agentRunLauncher;
    private final RunEventPublisher runEventPublisher;

    @PostMapping("/api/v1/projects/{projectId}/runs")
    public ResponseEntity<AgentRunResponse> startRun(
            @PathVariable Long projectId,
            @Valid @RequestBody AgentRunStartRequest request) {
        AgentRunResponse run = agentRunService.createRun(projectId, request);
        agentRunLauncher.launch(run.runId(), projectId, request);
        return ResponseEntity.accepted().body(run);
    }

    @GetMapping(value = "/api/v1/runs/{runId}/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(
            @PathVariable UUID runId,
            @RequestParam(required = false) Integer afterSequence,
            @RequestHeader(value = "Last-Event-ID", required = false) String lastEventId) {
        int resumeAfter = resolveAfterSequence(afterSequence, lastEventId);
        // Validate run existence up front so unknown runId returns 404 before opening an SSE stream.
        agentRunService.getRun(runId);
        return runEventPublisher.subscribeAndReplay(runId, resumeAfter, seq -> {
            RunStepPollResponse poll = agentRunService.pollSteps(runId, seq);
            return new RunEventPublisher.ReplaySnapshot(poll.run().status(), poll.steps());
        });
    }

    @PostMapping("/api/v1/runs/{runId}/step")
    public RunStepPollResponse pollSteps(
            @PathVariable UUID runId,
            @RequestParam(defaultValue = "-1") int afterSequence) {
        return agentRunService.pollSteps(runId, afterSequence);
    }

    @PostMapping("/api/v1/runs/{runId}/resume")
    public ResponseEntity<AgentRunResponse> resumeRun(
            @PathVariable UUID runId,
            @Valid @RequestBody AgentRunResumeRequest request) {
        var resumed = agentRunService.prepareResume(runId, request);
        agentRunLauncher.resume(runId, resumed.run().projectId(), resumed.originalRequest(), request);
        return ResponseEntity.accepted().body(resumed.run());
    }

    @GetMapping("/api/v1/runs/{runId}/export")
    public AgentRunExportResponse exportRun(@PathVariable UUID runId) {
        return agentRunService.exportRun(runId);
    }

    private int resolveAfterSequence(Integer afterSequence, String lastEventId) {
        if (afterSequence != null) {
            return afterSequence;
        }
        if (lastEventId != null && !lastEventId.isBlank()) {
            String seqPart = lastEventId.contains(":")
                    ? lastEventId.substring(lastEventId.lastIndexOf(':') + 1)
                    : lastEventId;
            try {
                return Integer.parseInt(seqPart.trim());
            } catch (NumberFormatException ignored) {
                return -1;
            }
        }
        return -1;
    }
}
