package com.scopepilot.backend.services.impl;

import com.scopepilot.backend.domain.dto.TraceStepResponse;
import com.scopepilot.backend.domain.enums.AgentRunStatus;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntFunction;

@Slf4j
@Component
public class RunEventPublisher {

    private final ConcurrentHashMap<UUID, Set<EmitterEntry>> emitters = new ConcurrentHashMap<>();

    public SseEmitter subscribeAndReplay(
            UUID runId,
            int afterSequence,
            IntFunction<ReplaySnapshot> snapshotLoader) {
        SseEmitter emitter = new SseEmitter(0L);
        EmitterEntry entry = new EmitterEntry(emitter);
        Set<EmitterEntry> runEmitters = emitters.computeIfAbsent(runId, ignored -> ConcurrentHashMap.newKeySet());
        runEmitters.add(entry);
        emitter.onCompletion(() -> remove(runId, entry));
        emitter.onTimeout(() -> remove(runId, entry));
        emitter.onError(error -> remove(runId, entry));

        ReplaySnapshot snapshot = snapshotLoader.apply(afterSequence);
        int lastSent = afterSequence;
        for (TraceStepResponse step : snapshot.steps()) {
            if (!sendStep(runId, entry, step)) {
                return emitter;
            }
            lastSent = Math.max(lastSent, step.sequenceNo());
        }

        // Drain live events buffered during replay under the entry lock so ordering and completion stay exact.
        synchronized (entry) {
            while (!entry.pendingSteps.isEmpty()) {
                TraceStepResponse pending = entry.pendingSteps.poll();
                if (pending.sequenceNo() > lastSent) {
                    if (!sendStep(runId, entry, pending)) {
                        return emitter;
                    }
                    lastSent = pending.sequenceNo();
                }
            }
            entry.lastSentSequence = lastSent;
            entry.replaying = false;

            AgentRunStatus terminal = entry.pendingTerminalStatus != null
                    ? entry.pendingTerminalStatus
                    : (isTerminal(snapshot.status()) ? snapshot.status() : null);
            if (terminal != null) {
                completeEntry(runId, entry, terminal);
            }
        }
        return emitter;
    }

    public void publish(TraceStepResponse step) {
        Set<EmitterEntry> runEmitters = emitters.get(step.runId());
        if (runEmitters == null) {
            return;
        }
        for (EmitterEntry entry : runEmitters) {
            synchronized (entry) {
                if (entry.closed) {
                    continue;
                }
                if (entry.replaying) {
                    entry.pendingSteps.add(step);
                    continue;
                }
                if (step.sequenceNo() <= entry.lastSentSequence) {
                    continue;
                }
                if (sendStep(step.runId(), entry, step)) {
                    entry.lastSentSequence = step.sequenceNo();
                }
            }
        }
    }

    public void finish(UUID runId, AgentRunStatus status) {
        Set<EmitterEntry> runEmitters = emitters.get(runId);
        if (runEmitters == null) {
            return;
        }
        for (EmitterEntry entry : runEmitters) {
            synchronized (entry) {
                if (entry.closed) {
                    continue;
                }
                if (entry.replaying) {
                    entry.pendingTerminalStatus = status;
                    continue;
                }
                completeEntry(runId, entry, status);
            }
        }
    }

    public void send(UUID runId, SseEmitter emitter, TraceStepResponse step) {
        try {
            emitter.send(SseEmitter.event()
                    .id(runId + ":" + step.sequenceNo())
                    .name("trace-step")
                    .data(step));
        } catch (IOException | IllegalStateException exception) {
            log.debug("Closing disconnected trace stream for run {}", runId);
            emitter.completeWithError(exception);
        }
    }

    private boolean sendStep(UUID runId, EmitterEntry entry, TraceStepResponse step) {
        try {
            entry.emitter.send(SseEmitter.event()
                    .id(runId + ":" + step.sequenceNo())
                    .name("trace-step")
                    .data(step));
            return true;
        } catch (IOException | IllegalStateException exception) {
            log.debug("Closing disconnected trace stream for run {}", runId);
            entry.closed = true;
            remove(runId, entry);
            safeCompleteWithError(entry.emitter, exception);
            return false;
        }
    }

    private void completeEntry(UUID runId, EmitterEntry entry, AgentRunStatus status) {
        entry.closed = true;
        remove(runId, entry);
        try {
            entry.emitter.send(SseEmitter.event().name("run-status").data(status.name()));
            entry.emitter.complete();
        } catch (IOException | IllegalStateException exception) {
            log.debug("Closing trace stream for run {}", runId);
            safeCompleteWithError(entry.emitter, exception);
        }
    }

    private void safeCompleteWithError(SseEmitter emitter, Exception exception) {
        try {
            emitter.completeWithError(exception);
        } catch (IllegalStateException ignored) {
        }
    }

    private void remove(UUID runId, EmitterEntry entry) {
        Set<EmitterEntry> runEmitters = emitters.get(runId);
        if (runEmitters != null) {
            runEmitters.remove(entry);
            if (runEmitters.isEmpty()) {
                emitters.remove(runId, runEmitters);
            }
        }
    }

    private static boolean isTerminal(AgentRunStatus status) {
        return status == AgentRunStatus.COMPLETED
                || status == AgentRunStatus.FAILED
                || status == AgentRunStatus.WAITING_FOR_USER;
    }

    public record ReplaySnapshot(AgentRunStatus status, List<TraceStepResponse> steps) {
    }

    private static final class EmitterEntry {
        private final SseEmitter emitter;
        private final Queue<TraceStepResponse> pendingSteps = new ArrayDeque<>();
        private boolean replaying = true;
        private boolean closed = false;
        private int lastSentSequence = -1;
        private AgentRunStatus pendingTerminalStatus;

        private EmitterEntry(SseEmitter emitter) {
            this.emitter = emitter;
        }
    }
}
