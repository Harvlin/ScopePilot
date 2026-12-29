package com.scopepilot.backend.services;

import com.scopepilot.backend.domain.dto.ActionApprovalResponse;
import com.scopepilot.backend.domain.dto.ActionCreateRequest;
import com.scopepilot.backend.domain.dto.ActionDraftUpdateRequest;
import com.scopepilot.backend.domain.dto.ActionExecuteRequest;
import com.scopepilot.backend.domain.dto.ActionExecutionResponse;
import com.scopepilot.backend.domain.dto.ActionResponse;
import com.scopepilot.backend.domain.dto.StrategySelectionRequest;

import java.util.List;

public interface ActionService {

    List<ActionResponse> selectStrategy(Long projectId, Long findingId, StrategySelectionRequest request);

    List<ActionResponse> resolveFinding(Long findingId, StrategySelectionRequest request);

    ActionResponse createAction(Long projectId, Long findingId, ActionCreateRequest request);

    List<ActionResponse> getProjectActions(Long projectId);

    ActionResponse getAction(Long actionId);

    ActionResponse updateDraft(Long actionId, ActionDraftUpdateRequest request);

    ActionApprovalResponse approveAction(Long actionId);

    ActionResponse rejectAction(Long actionId);

    ActionExecutionResponse executeAction(Long actionId, ActionExecuteRequest request);

    byte[] renderChangeOrderPdf(Long actionId);
}
