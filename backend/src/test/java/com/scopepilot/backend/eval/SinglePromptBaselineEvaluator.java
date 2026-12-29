package com.scopepilot.backend.eval;

import com.scopepilot.backend.domain.enums.FindingType;
import com.scopepilot.backend.services.impl.GeminiClient;
import com.scopepilot.backend.services.impl.UntrustedDataEnvelope;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;

public class SinglePromptBaselineEvaluator {

    private final GeminiClient geminiClient;
    private final ObjectMapper objectMapper;

    public SinglePromptBaselineEvaluator(GeminiClient geminiClient, ObjectMapper objectMapper) {
        this.geminiClient = geminiClient;
        this.objectMapper = objectMapper;
    }

    public BaselineResult evaluate(JsonNode datasetNode) {
        if (geminiClient == null || !geminiClient.isEnabled()) {
            return new BaselineResult(false, Set.of(), 0, 0, 0, 0L);
        }
        long startedNanos = System.nanoTime();
        String systemPrompt = "You are a single-prompt baseline contract/chat auditor. "
                + "Return strictly valid JSON: {\"findingTypes\":[...],\"revisionCount\":number}. "
                + "Allowed findingTypes: OUT_OF_SCOPE, REVISION_OVERAGE, LATE_PAYMENT, DEADLINE_SHIFT, IMPLICIT_COMMITMENT.";
        String userPrompt = "Analyze the untrusted contract and chat below:\n"
                + UntrustedDataEnvelope.wrap("CONTRACT", datasetNode.path("agreementItems").toString()) + "\n"
                + UntrustedDataEnvelope.wrap("MILESTONES", datasetNode.path("milestones").toString()) + "\n"
                + UntrustedDataEnvelope.wrap("CHAT", datasetNode.path("messages").toString());

        Optional<GeminiClient.GeminiTurnResponse> response = geminiClient.generateText(systemPrompt, userPrompt);
        long latencyMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedNanos);
        if (response.isEmpty()) {
            return new BaselineResult(false, Set.of(), 0, 0, 0, latencyMs);
        }

        GeminiClient.GeminiTurnResponse turn = response.get();
        Set<FindingType> predicted = EnumSet.noneOf(FindingType.class);
        int revisionCount = 0;
        try {
            String raw = stripCodeFences(turn.textResponse());
            JsonNode parsed = objectMapper.readTree(raw);
            for (JsonNode typeNode : parsed.path("findingTypes")) {
                try {
                    predicted.add(FindingType.valueOf(typeNode.asText().trim().toUpperCase()));
                } catch (IllegalArgumentException ignored) {
                }
            }
            revisionCount = parsed.path("revisionCount").asInt(0);
        } catch (Exception ignored) {
        }

        GeminiClient.TokenUsage usage = turn.usage() != null ? turn.usage() : GeminiClient.TokenUsage.zero();
        return new BaselineResult(true, predicted, revisionCount, usage.totalTokens(), usage.promptTokens(), latencyMs);
    }

    private String stripCodeFences(String text) {
        if (text == null) {
            return "{}";
        }
        String trimmed = text.trim();
        if (trimmed.startsWith("```")) {
            trimmed = trimmed.replaceAll("^```(?:json)?\\R?", "").replaceAll("\\R?```$", "").trim();
        }
        return trimmed;
    }

    public record BaselineResult(
            boolean executed,
            Set<FindingType> predictedTypes,
            int predictedRevisionCount,
            int totalTokens,
            int promptTokens,
            long latencyMs
    ) {
    }
}
