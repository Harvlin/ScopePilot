package com.scopepilot.backend.services;

import com.scopepilot.backend.domain.entities.Action;

public interface ApprovalTokenService {

    Action approveAndMint(Long actionId);

    Action invalidateOnDraftEdit(Action action, String updatedDraftContent);

    Action verifyAndConsumeT2(Long actionId, String approvalToken, String expectedPayloadHash);
}
