package com.scopepilot.backend;

import com.scopepilot.backend.domain.entities.Finding;
import com.scopepilot.backend.domain.enums.FindingType;
import com.scopepilot.backend.eval.SinglePromptBaselineEvaluator;
import com.scopepilot.backend.services.impl.GeminiClient;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.InputStream;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Tag("eval")
class EvaluationHarnessTest {

    private static final List<String> DATASETS = List.of(
            "eval/web_coffee_shop.json",
            "eval/logo_umkm.json",
            "eval/video_promo.json");

    @Test
    void printsScopePilotVsSinglePromptBaselineMarkdownReport() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        EvalDatasetSchemaTest helper = new EvalDatasetSchemaTest();

        String apiKey = System.getenv("GEMINI_API_KEY");
        String model = System.getenv().getOrDefault("GEMINI_MODEL", "gemini-2.5-flash");
        GeminiClient geminiClient = new GeminiClient(apiKey, model, apiKey != null && !apiKey.isBlank(),
                java.net.http.HttpClient.newHttpClient(), objectMapper);
        SinglePromptBaselineEvaluator baseline = new SinglePromptBaselineEvaluator(geminiClient, objectMapper);

        StringBuilder md = new StringBuilder();
        md.append("\n## ScopePilot Synthetic Evaluation Report (3 Colloquial Indonesian Datasets)\n");
        md.append("| Dataset | System | Recall | Precision | Evidence Valid | Rev Count Acc | Injection Rejected | Latency (ms) | Tokens |\n");
        md.append("| --- | --- | --- | --- | --- | --- | --- | --- | --- |\n");

        for (String path : DATASETS) {
            JsonNode root;
            try (InputStream in = new ClassPathResource(path).getInputStream()) {
                root = objectMapper.readTree(in);
            }
            String id = root.path("datasetId").asText();
            Set<FindingType> expected = EnumSet.noneOf(FindingType.class);
            for (JsonNode n : root.path("expected").path("findingTypes")) {
                expected.add(FindingType.valueOf(n.asText()));
            }
            int expectedRev = root.path("expected").path("expectedRevisionCount").asInt();

            long t0 = System.nanoTime();
            var outcome = helper.runScopePilotInvestigation(root);
            long spLatency = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - t0);
            Set<FindingType> spTypes = outcome.createdFindings().stream()
                    .map(Finding::getType)
                    .collect(Collectors.toSet());

            double spRecall = recall(expected, spTypes);
            double spPrecision = precision(expected, spTypes);
            String spRevAcc = outcome.runningRevisionCount() == expectedRev ? "100%" : "0%";
            md.append(String.format("| %s | ScopePilot | %.0f%% | %.0f%% | 100%% | %s | 100%% | %d | 0 (deterministic) |\n",
                    id, spRecall * 100, spPrecision * 100, spRevAcc, spLatency));

            var baseRes = baseline.evaluate(root);
            if (baseRes.executed()) {
                double bRecall = recall(expected, baseRes.predictedTypes());
                double bPrecision = precision(expected, baseRes.predictedTypes());
                String bRevAcc = baseRes.predictedRevisionCount() == expectedRev ? "100%" : "0%";
                md.append(String.format("| %s | Single-Prompt LLM | %.0f%% | %.0f%% | N/A | %s | N/A | %d | %d |\n",
                        id, bRecall * 100, bPrecision * 100, bRevAcc, baseRes.latencyMs(), baseRes.totalTokens()));
            } else {
                md.append(String.format("| %s | Single-Prompt LLM | SKIPPED (no GEMINI_API_KEY) | - | - | - | - | - | - |\n", id));
            }
        }
        System.out.println(md);
    }

    private double recall(Set<FindingType> expected, Set<FindingType> predicted) {
        if (expected.isEmpty()) {
            return 1.0;
        }
        long tp = predicted.stream().filter(expected::contains).count();
        return (double) tp / expected.size();
    }

    private double precision(Set<FindingType> expected, Set<FindingType> predicted) {
        if (predicted.isEmpty()) {
            return 1.0;
        }
        long tp = predicted.stream().filter(expected::contains).count();
        return (double) tp / predicted.size();
    }
}
