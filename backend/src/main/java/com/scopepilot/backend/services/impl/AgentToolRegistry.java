package com.scopepilot.backend.services.impl;

import com.scopepilot.backend.domain.enums.ActionTier;
import com.scopepilot.backend.exceptions.ResourceNotFoundException;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
public class AgentToolRegistry {

    private static final Map<String, String> TOOL_ALIASES = Map.of(
            "match_clauses_batch", "match_clauses",
            "estimate_impacts_batch", "estimate_impact");

    private final Map<String, AgentTool> tools;
    private final T2ApprovalGate approvalGate;

    public AgentToolRegistry(PhaseThreeToolSet toolSet, T2ApprovalGate approvalGate) {
        this.tools = toolSet.tools().stream().collect(
                Collectors.toUnmodifiableMap(AgentTool::name, tool -> tool));
        this.approvalGate = approvalGate;
    }

    public AgentToolResult execute(String name, AgentToolContext context, Map<String, Object> arguments)
            throws Exception {
        String canonicalName = TOOL_ALIASES.getOrDefault(name, name);
        AgentTool tool = tools.get(canonicalName);
        if (tool == null) {
            throw new ResourceNotFoundException("Unknown agent tool: " + name);
        }
        if (tool.tier() == ActionTier.T2) {
            approvalGate.authorize(context, tool.name(), arguments);
        }
        return tool.execute(context, arguments);
    }

    public List<ToolDefinition> definitions() {
        return tools.values().stream()
                .map(tool -> new ToolDefinition(tool.name(), tool.tier()))
                .sorted(java.util.Comparator.comparing(ToolDefinition::name))
                .toList();
    }

    public record ToolDefinition(String name, ActionTier tier) {
    }
}
