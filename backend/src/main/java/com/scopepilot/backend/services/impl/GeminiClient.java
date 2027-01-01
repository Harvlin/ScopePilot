package com.scopepilot.backend.services.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Slf4j
@Component
public class GeminiClient {

    private static final String GEMINI_BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models/";

    private final String apiKey;
    private final String model;
    private final boolean enabled;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;

    @Autowired
    public GeminiClient(
            @Value("${scopepilot.gemini.api-key:}") String apiKey,
            @Value("${scopepilot.gemini.model:gemini-2.5-flash}") String model,
            @Value("${scopepilot.gemini.enabled:true}") boolean enabled,
            ObjectMapper objectMapper) {
        this(apiKey, model, enabled,
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build(),
                objectMapper);
    }

    public GeminiClient(
            String apiKey,
            String model,
            boolean enabled,
            HttpClient httpClient,
            ObjectMapper objectMapper) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model == null || model.isBlank() ? "gemini-2.5-flash" : model.trim();
        this.enabled = enabled;
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
    }

    public boolean isEnabled() {
        return enabled && !apiKey.isBlank();
    }

    public String modelName() {
        return model;
    }

    public Optional<GeminiTurnResponse> requestNextAction(
            String systemInstruction,
            String userContext,
            List<ToolDeclaration> toolDeclarations) {
        if (!isEnabled()) {
            return Optional.empty();
        }
        return invokeGenerateContent(buildRequestPayload(systemInstruction, userContext, toolDeclarations));
    }

    public Optional<GeminiTurnResponse> requestNextTurn(
            String systemInstruction,
            List<ConversationMessage> conversationHistory,
            List<ToolDeclaration> toolDeclarations) {
        if (!isEnabled()) {
            return Optional.empty();
        }
        return invokeGenerateContent(buildMultiTurnPayload(systemInstruction, conversationHistory, toolDeclarations));
    }

    public Optional<GeminiTurnResponse> generateText(String systemInstruction, String userContext) {
        if (!isEnabled()) {
            return Optional.empty();
        }
        return invokeGenerateContent(buildRequestPayload(systemInstruction, userContext, List.of()));
    }

    private Optional<GeminiTurnResponse> invokeGenerateContent(ObjectNode payload) {
        try {
            String jsonBody = objectMapper.writeValueAsString(payload);
            URI uri = URI.create(GEMINI_BASE_URL + model + ":generateContent");
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofSeconds(18))
                    .header("Content-Type", "application/json")
                    .header("x-goog-api-key", apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.warn("Gemini API returned HTTP {}; falling back to deterministic planner", response.statusCode());
                return Optional.empty();
            }
            return parseResponse(response.body());
        } catch (IOException | RuntimeException exception) {
            log.warn("Gemini API call failed ({}); falling back to deterministic planner",
                    exception.getClass().getSimpleName());
            return Optional.empty();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        }
    }

    private ObjectNode buildRequestPayload(
            String systemInstruction,
            String userContext,
            List<ToolDeclaration> toolDeclarations) {
        return buildMultiTurnPayload(
                systemInstruction,
                List.of(ConversationMessage.userText(userContext)),
                toolDeclarations);
    }

    private ObjectNode buildMultiTurnPayload(
            String systemInstruction,
            List<ConversationMessage> conversationHistory,
            List<ToolDeclaration> toolDeclarations) {
        ObjectNode root = objectMapper.createObjectNode();
        ObjectNode sysNode = root.putObject("systemInstruction");
        sysNode.putArray("parts").addObject().put("text", systemInstruction);

        ArrayNode contents = root.putArray("contents");
        for (ConversationMessage message : conversationHistory) {
            ObjectNode turn = contents.addObject();
            turn.put("role", message.role());
            ArrayNode parts = turn.putArray("parts");
            if (message.text() != null) {
                parts.addObject().put("text", message.text());
            } else if (message.functionCallName() != null) {
                ObjectNode call = parts.addObject().putObject("functionCall");
                call.put("name", message.functionCallName());
                call.set("args", objectMapper.valueToTree(
                        message.functionCallArgs() == null ? Map.of() : message.functionCallArgs()));
            } else if (message.functionResponseName() != null) {
                ObjectNode resp = parts.addObject().putObject("functionResponse");
                resp.put("name", message.functionResponseName());
                resp.set("response", objectMapper.valueToTree(
                        message.functionResponseData() == null ? Map.of() : message.functionResponseData()));
            }
        }

        if (toolDeclarations != null && !toolDeclarations.isEmpty()) {
            ArrayNode tools = root.putArray("tools");
            ArrayNode declarations = tools.addObject().putArray("functionDeclarations");
            for (ToolDeclaration tool : toolDeclarations) {
                ObjectNode decl = declarations.addObject();
                decl.put("name", tool.name());
                decl.put("description", tool.description());
                ObjectNode params = decl.putObject("parameters");
                params.put("type", "OBJECT");
                ObjectNode props = params.putObject("properties");
                tool.parameterDescriptions().forEach((paramName, desc) ->
                        props.putObject(paramName).put("type", "STRING").put("description", desc));
            }
        }
        return root;
    }

    private Optional<GeminiTurnResponse> parseResponse(String responseBody) {
        JsonNode root = objectMapper.readTree(responseBody);
        JsonNode usageNode = root.path("usageMetadata");
        int promptTokens = usageNode.path("promptTokenCount").asInt(0);
        int outputTokens = usageNode.path("candidatesTokenCount").asInt(0);
        int totalTokens = usageNode.path("totalTokenCount").asInt(promptTokens + outputTokens);
        TokenUsage usage = new TokenUsage(promptTokens, outputTokens, totalTokens);

        JsonNode parts = root.path("candidates").path(0).path("content").path("parts");
        if (!parts.isArray()) {
            return Optional.empty();
        }
        String text = null;
        for (JsonNode part : parts) {
            if (part.has("functionCall")) {
                JsonNode call = part.get("functionCall");
                String toolName = call.path("name").asText("");
                Map<String, Object> args = objectMapper.convertValue(
                        call.path("args"),
                        new tools.jackson.core.type.TypeReference<Map<String, Object>>() {});
                return Optional.of(new GeminiTurnResponse(toolName, args == null ? Map.of() : args, null, usage));
            }
            if (part.has("text")) {
                text = part.get("text").asText();
            }
        }
        return text == null ? Optional.empty() : Optional.of(new GeminiTurnResponse(null, Map.of(), text, usage));
    }

    public record ToolDeclaration(
            String name,
            String description,
            Map<String, String> parameterDescriptions
    ) {
    }

    public record ConversationMessage(
            String role,
            String text,
            String functionCallName,
            Map<String, Object> functionCallArgs,
            String functionResponseName,
            Map<String, Object> functionResponseData
    ) {
        public static ConversationMessage userText(String text) {
            return new ConversationMessage("user", text, null, null, null, null);
        }

        public static ConversationMessage modelFunctionCall(String name, Map<String, Object> args) {
            return new ConversationMessage("model", null, name, args, null, null);
        }

        public static ConversationMessage userFunctionResponse(String name, Map<String, Object> responseData) {
            return new ConversationMessage("user", null, null, null, name, responseData);
        }
    }

    public record TokenUsage(
            int promptTokens,
            int outputTokens,
            int totalTokens
    ) {
        public static TokenUsage zero() {
            return new TokenUsage(0, 0, 0);
        }
    }

    public record GeminiTurnResponse(
            String functionCallName,
            Map<String, Object> arguments,
            String textResponse,
            TokenUsage usage
    ) {
        public GeminiTurnResponse(String functionCallName, Map<String, Object> arguments, String textResponse) {
            this(functionCallName, arguments, textResponse, TokenUsage.zero());
        }
    }
}
