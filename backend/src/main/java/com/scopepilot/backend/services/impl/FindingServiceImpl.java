package com.scopepilot.backend.services.impl;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import com.scopepilot.backend.domain.dto.AuditDisclaimer;
import com.scopepilot.backend.domain.dto.FindingCreateRequest;
import com.scopepilot.backend.domain.dto.FindingResponse;
import com.scopepilot.backend.domain.dto.FindingSubmissionResponse;
import com.scopepilot.backend.domain.entities.Finding;
import com.scopepilot.backend.domain.entities.Project;
import com.scopepilot.backend.domain.enums.EvidenceType;
import com.scopepilot.backend.domain.enums.FindingStatus;
import com.scopepilot.backend.domain.enums.FindingType;
import com.scopepilot.backend.exceptions.EvidenceValidationException;
import com.scopepilot.backend.exceptions.ResourceNotFoundException;
import com.scopepilot.backend.mappers.FindingMapper;
import com.scopepilot.backend.repositories.FindingRepository;
import com.scopepilot.backend.repositories.ProjectRepository;
import com.scopepilot.backend.services.FindingService;
import com.scopepilot.backend.validators.FindingEvidenceValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;

@Service
@RequiredArgsConstructor
public class FindingServiceImpl implements FindingService {

    private static final BigDecimal MIN_CONFIDENCE = new BigDecimal("0.700");

    private final ProjectRepository projectRepository;
    private final FindingRepository findingRepository;
    private final FindingEvidenceValidator evidenceValidator;
    private final FindingMapper findingMapper;
    private final ObjectMapper objectMapper;
    private final ImpactCalculator impactCalculator;

    @Override
    @Transactional
    public FindingSubmissionResponse createFinding(Long projectId, FindingCreateRequest request) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));

        boolean requiresUserInput = request.type() == FindingType.AMBIGUOUS
                || request.confidence().compareTo(MIN_CONFIDENCE) < 0;
        FindingType storedType = requiresUserInput ? FindingType.AMBIGUOUS : request.type();
        ObjectNode payload;
        ImpactCalculator.CalculationResult calculation = new ImpactCalculator.CalculationResult(
                List.of(),
                BigDecimal.ZERO.setScale(2),
                BigDecimal.ZERO.setScale(2),
                0,
                null,
                false,
                null);
        if (request.type() == FindingType.AMBIGUOUS) {
            payload = asObject(request.evidencePayload());
        } else if (requiresUserInput) {
            payload = ambiguityPayload(request.type(),
                    "Please clarify whether this is a " + request.type().name().toLowerCase()
                            + " finding before it is treated as a conclusion.");
        } else {
            payload = asObject(request.evidencePayload());
            if (request.type() == FindingType.LATE_PAYMENT) {
                payload.put("current_date", LocalDate.now().toString());
                var dueDateNode = payload.path("payment_milestone").path("due_date");
                if (dueDateNode.isTextual()) {
                    try {
                        long overdueDays = impactCalculator.overdueDays(
                                LocalDate.parse(dueDateNode.asText()), LocalDate.now());
                        payload.put("overdue_days", overdueDays);
                    } catch (DateTimeParseException exception) {
                        throw new EvidenceValidationException(
                                "payment_milestone.due_date must use ISO date format (YYYY-MM-DD)");
                    }
                }
            } else {
                var impactItems = payload.path("impact_items");
                if (impactItems.isMissingNode() || !impactItems.isArray() || impactItems.isEmpty()) {
                    requiresUserInput = true;
                    storedType = FindingType.AMBIGUOUS;
                    payload = ambiguityPayload(request.type(),
                            "Which standard-hour catalog item should be used to estimate this finding's impact?");
                } else {
                    List<String> requestedItems = new java.util.ArrayList<>();
                    for (var item : impactItems) {
                        if (!item.isTextual() || item.asText().isBlank()) {
                            throw new EvidenceValidationException(
                                    "impact_items must contain non-empty catalog descriptions");
                        }
                        requestedItems.add(item.asText().trim());
                    }
                    calculation = impactCalculator.estimate(projectId, requestedItems);
                    if (calculation.requiresUserInput()) {
                        requiresUserInput = true;
                        storedType = FindingType.AMBIGUOUS;
                        payload = ambiguityPayload(request.type(), calculation.question());
                    } else if (request.type() == FindingType.DEADLINE_SHIFT) {
                        payload.put("estimated_day_shift", calculation.deadlineShiftDays());
                        if (calculation.shiftedDeadline() != null) {
                            payload.put("shifted_deadline", calculation.shiftedDeadline().toString());
                        }
                    }
                }
            }
        }
        if (!requiresUserInput) {
            var missingEvidence = evidenceValidator.missingEvidenceQuestion(storedType, payload);
            if (missingEvidence.isPresent()) {
                requiresUserInput = true;
                storedType = FindingType.AMBIGUOUS;
                payload = ambiguityPayload(request.type(), missingEvidence.get());
            }
        }
        var evidenceType = evidenceValidator.validate(storedType, payload, request.confidence());
        String evidenceJson;
        try {
            evidenceJson = objectMapper.writeValueAsString(payload);
        } catch (JacksonException exception) {
            throw new EvidenceValidationException("Evidence payload could not be serialized");
        }

        Finding finding = findingRepository.save(Finding.builder()
                .project(project)
                .type(storedType)
                .evidenceType(evidenceType)
                .evidencePayload(evidenceJson)
                .confidence(request.confidence())
                .estimatedHours(requiresUserInput ? null : calculation.totalHours())
                .estimatedCost(requiresUserInput ? null : calculation.totalCost())
                .deadlineShiftDays(requiresUserInput ? 0 : calculation.deadlineShiftDays())
                .status(FindingStatus.OPEN)
                .build());
        String question = requiresUserInput ? payload.path("question").asText() : null;
        return new FindingSubmissionResponse(
                findingMapper.toResponse(finding),
                requiresUserInput,
                question,
                AuditDisclaimer.ESTIMATE_ONLY);
    }

    private ObjectNode ambiguityPayload(FindingType candidateType, String question) {
        ObjectNode ambiguity = objectMapper.createObjectNode();
        ambiguity.put("candidate_type", candidateType.name());
        ambiguity.put("question", question);
        return ambiguity;
    }

    private ObjectNode asObject(JsonNode payload) {
        if (payload == null || !payload.isObject()) {
            throw new EvidenceValidationException("Evidence payload must be a JSON object");
        }
        return (ObjectNode) payload.deepCopy();
    }

    @Override
    @Transactional(readOnly = true)
    public List<FindingResponse> getProjectFindings(Long projectId) {
        if (!projectRepository.existsById(projectId)) {
            throw new ResourceNotFoundException("Project not found: " + projectId);
        }
        List<Finding> findings = findingRepository.findByProjectIdOrderByIdAsc(projectId);
        findings.forEach(this::validateStoredFinding);
        return findingMapper.toResponses(findings);
    }

    private void validateStoredFinding(Finding finding) {
        try {
            JsonNode payload = objectMapper.readTree(finding.getEvidencePayload());
            EvidenceType validatedType = evidenceValidator.validate(
                    finding.getType(), payload, finding.getConfidence());
            if (validatedType != finding.getEvidenceType()) {
                throw new EvidenceValidationException("Stored evidence type does not match the finding type");
            }
        } catch (JacksonException exception) {
            throw new EvidenceValidationException("Stored finding evidence is not valid JSON");
        }
    }
}
