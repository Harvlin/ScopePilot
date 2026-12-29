package com.scopepilot.backend.domain.dto;

import java.util.List;

public record AgentRunExportResponse(
        AgentRunResponse run,
        List<TraceStepResponse> traceSteps,
        List<FindingResponse> findings,
        List<ActionResponse> actions,
        HiddenBillResponse hiddenBill,
        String disclaimer
) {
}
