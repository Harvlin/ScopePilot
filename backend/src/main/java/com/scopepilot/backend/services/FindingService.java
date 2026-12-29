package com.scopepilot.backend.services;

import com.scopepilot.backend.domain.dto.FindingCreateRequest;
import com.scopepilot.backend.domain.dto.FindingResponse;
import com.scopepilot.backend.domain.dto.FindingSubmissionResponse;
import com.scopepilot.backend.domain.dto.HiddenBillResponse;

import java.util.List;

public interface FindingService {

    FindingSubmissionResponse createFinding(Long projectId, FindingCreateRequest request);

    List<FindingResponse> getProjectFindings(Long projectId);

    HiddenBillResponse getHiddenBill(Long projectId);
}
