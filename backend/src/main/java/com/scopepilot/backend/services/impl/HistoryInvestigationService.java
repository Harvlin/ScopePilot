package com.scopepilot.backend.services.impl;

import com.scopepilot.backend.domain.dto.AuditDisclaimer;
import com.scopepilot.backend.domain.dto.HiddenBillResponse;
import com.scopepilot.backend.domain.entities.AgreementItem;
import com.scopepilot.backend.domain.entities.Finding;
import com.scopepilot.backend.domain.entities.Message;
import com.scopepilot.backend.domain.entities.PaymentMilestone;
import com.scopepilot.backend.domain.entities.Project;
import com.scopepilot.backend.domain.enums.AgreementItemType;
import com.scopepilot.backend.domain.enums.ConfirmationStatus;
import com.scopepilot.backend.domain.enums.EvidenceType;
import com.scopepilot.backend.domain.enums.FindingStatus;
import com.scopepilot.backend.domain.enums.FindingType;
import com.scopepilot.backend.domain.enums.MessageSender;
import com.scopepilot.backend.domain.enums.PaymentStatus;
import com.scopepilot.backend.exceptions.ResourceNotFoundException;
import com.scopepilot.backend.repositories.AgreementItemRepository;
import com.scopepilot.backend.repositories.FindingRepository;
import com.scopepilot.backend.repositories.MessageRepository;
import com.scopepilot.backend.repositories.PaymentMilestoneRepository;
import com.scopepilot.backend.repositories.ProjectRepository;
import com.scopepilot.backend.validators.FindingEvidenceValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class HistoryInvestigationService {

    private static final Pattern REVISION_COUNT_PATTERN = Pattern.compile("(\\d+)");

    private final ProjectRepository projectRepository;
    private final AgreementItemRepository agreementItemRepository;
    private final PaymentMilestoneRepository paymentMilestoneRepository;
    private final MessageRepository messageRepository;
    private final FindingRepository findingRepository;
    private final DeterministicChatTriager chatTriager;
    private final ImpactCalculator impactCalculator;
    private final FindingEvidenceValidator evidenceValidator;
    private final ObjectMapper objectMapper;

    @Transactional
    public InvestigationOutcome investigateHistory(
            Long projectId,
            List<String> requestedImpactItems,
            LocalDate currentDate) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));
        LocalDate effectiveDate = currentDate == null ? LocalDate.now() : currentDate;
        List<AgreementItem> agreementItems = agreementItemRepository.findByProjectIdOrderByIdAsc(projectId);
        List<PaymentMilestone> milestones = paymentMilestoneRepository.findByProjectIdOrderByIdAsc(projectId);
        List<Message> messages = messageRepository.findByProjectIdOrderBySentAtAsc(projectId);

        DeterministicChatTriager.TriageResult triage = chatTriager.triage(messages, true);
        List<Finding> existing = findingRepository.findByProjectIdOrderByIdAsc(projectId);
        List<Finding> createdFindings = new ArrayList<>();
        String userQuestion = null;

        // 1. Ledger-driven late payment check (status == UNPAID && today > dueDate).
        for (PaymentMilestone milestone : milestones) {
            if (milestone.getStatus() == PaymentStatus.UNPAID && effectiveDate.isAfter(milestone.getDueDate())) {
                if (hasMatchingMilestoneFinding(existing, milestone.getId())
                        || hasMatchingMilestoneFinding(createdFindings, milestone.getId())) {
                    continue;
                }
                List<Long> reinforcingIds = triage.candidates().stream()
                        .filter(c -> "LATE_PAYMENT".equals(c.suggestedCategory()))
                        .map(DeterministicChatTriager.TriagedCandidate::messageId)
                        .toList();
                long overdueDays = impactCalculator.overdueDays(milestone.getDueDate(), effectiveDate);

                ObjectNode payload = objectMapper.createObjectNode();
                ObjectNode msNode = payload.putObject("payment_milestone");
                msNode.put("id", milestone.getId());
                msNode.put("milestone_name", milestone.getMilestoneName());
                msNode.put("status", milestone.getStatus().name());
                msNode.put("due_date", milestone.getDueDate().toString());
                msNode.put("amount", milestone.getAmount());
                msNode.put("overdue_days", overdueDays);
                payload.put("current_date", effectiveDate.toString());
                payload.put("overdue_days", overdueDays);

                createdFindings.add(persistValidatedFinding(
                        project,
                        FindingType.LATE_PAYMENT,
                        new BigDecimal("0.980"),
                        payload,
                        BigDecimal.ZERO.setScale(2),
                        BigDecimal.ZERO.setScale(2),
                        0,
                        null,
                        reinforcingIds,
                        agreementItems,
                        milestones,
                        messages));
            }
        }

        // 2. History-wide revision tally + first_crossing_message_id.
        Optional<AgreementItem> revisionLimitItem = agreementItems.stream()
                .filter(i -> i.getType() == AgreementItemType.REVISION_LIMIT)
                .findFirst();
        List<DeterministicChatTriager.TriagedCandidate> revisionCandidates = triage.candidates().stream()
                .filter(c -> "REVISION_REQUEST".equals(c.suggestedCategory()))
                .toList();
        if (!revisionCandidates.isEmpty() && revisionLimitItem.isPresent()) {
            AgreementItem limitItem = revisionLimitItem.get();
            Optional<Integer> confirmedLimit = limitItem.getConfirmationStatus() == ConfirmationStatus.AMBIGUOUS
                    ? Optional.empty()
                    : parseInteger(limitItem.getValue());
            if (confirmedLimit.isEmpty()) {
                userQuestion = "Revision limit is unclear ('" + limitItem.getSourceQuote()
                        + "'). How many revision rounds are included?";
            } else {
                int limit = confirmedLimit.get();
                int baselineUsed = limitItem.getRevisionsUsed() == null ? 0 : limitItem.getRevisionsUsed();
                int totalRevisions = Math.max(baselineUsed, revisionCandidates.size());
                if (totalRevisions > limit) {
                    int crossingIndex = Math.max(0, limit - Math.max(0, baselineUsed - revisionCandidates.size()));
                    DeterministicChatTriager.TriagedCandidate crossing = revisionCandidates.get(
                            Math.min(crossingIndex, revisionCandidates.size() - 1));
                    List<Long> revMsgIds = revisionCandidates.stream()
                            .map(DeterministicChatTriager.TriagedCandidate::messageId)
                            .toList();
                    String catalogKey = requestedImpactItems != null && !requestedImpactItems.isEmpty()
                            ? requestedImpactItems.getFirst()
                            : "Minor UI revision";
                    var impact = impactCalculator.estimate(projectId, List.of(catalogKey));
                    if (!impact.requiresUserInput()) {
                        ObjectNode payload = objectMapper.createObjectNode();
                        payload.put("message_quote", unwrap(crossing.wrappedContent()));
                        payload.put("revision_limit", limit);
                        payload.put("revisions_used", totalRevisions);
                        payload.put("first_crossing_message_id", crossing.messageId());

                        Optional<Finding> existingRevision = findByType(existing, FindingType.REVISION_OVERAGE);
                        if (existingRevision.isPresent()) {
                            Finding current = existingRevision.get();
                            if (needsRevisionUpdate(current, totalRevisions)) {
                                updateExistingRevisionFinding(
                                        current, payload, revMsgIds, impact, crossing.messageId(),
                                        agreementItems, milestones, messages);
                            }
                        } else {
                            createdFindings.add(persistValidatedFinding(
                                    project,
                                    FindingType.REVISION_OVERAGE,
                                    new BigDecimal("0.910"),
                                    payload,
                                    impact.totalHours(),
                                    impact.totalCost(),
                                    impact.deadlineShiftDays(),
                                    crossing.messageId(),
                                    revMsgIds,
                                    agreementItems,
                                    milestones,
                                    messages));
                        }
                    }
                }
            }
        }

        // 3. Out-of-scope candidate detection against confirmed deliverables.
        List<String> deliverableValues = agreementItems.stream()
                .filter(i -> i.getType() == AgreementItemType.DELIVERABLE)
                .map(AgreementItem::getValue)
                .toList();
        if (!deliverableValues.isEmpty()) {
            Optional<DeterministicChatTriager.TriagedCandidate> scopeCandidate = triage.candidates().stream()
                    .filter(c -> "OUT_OF_SCOPE".equals(c.suggestedCategory()))
                    .findFirst();
            if (scopeCandidate.isPresent()) {
                DeterministicChatTriager.TriagedCandidate cand = scopeCandidate.get();
                String quote = unwrap(cand.wrappedContent());
                if (!hasMatchingQuoteFinding(existing, FindingType.OUT_OF_SCOPE, "message_quote", quote)) {
                    String itemKey = matchCatalogDescription(requestedImpactItems, quote);
                    if (itemKey != null) {
                        var impact = impactCalculator.estimate(projectId, List.of(itemKey));
                        if (!impact.requiresUserInput()) {
                            ObjectNode payload = objectMapper.createObjectNode();
                            payload.put("message_quote", quote);
                            ArrayNode rel = payload.putArray("related_deliverables");
                            deliverableValues.forEach(rel::add);
                            createdFindings.add(persistValidatedFinding(
                                    project,
                                    FindingType.OUT_OF_SCOPE,
                                    new BigDecimal("0.880"),
                                    payload,
                                    impact.totalHours(),
                                    impact.totalCost(),
                                    impact.deadlineShiftDays(),
                                    null,
                                    List.of(cand.messageId()),
                                    agreementItems,
                                    milestones,
                                    messages));
                        }
                    }
                }
            }
        }

        // 3b. Deadline-shift detection when client requests schedule extension against a confirmed DEADLINE.
        Optional<AgreementItem> deadlineItem = agreementItems.stream()
                .filter(i -> i.getType() == AgreementItemType.DEADLINE)
                .findFirst();
        if (deadlineItem.isPresent()) {
            Optional<Message> shiftMessage = messages.stream()
                    .filter(m -> m.getSender() == MessageSender.CLIENT)
                    .filter(m -> {
                        String lower = m.getContent().toLowerCase(Locale.ROOT);
                        return lower.contains("geser deadline") || lower.contains("undur deadline")
                                || lower.contains("delay");
                    })
                    .findFirst();
            if (shiftMessage.isPresent() && !hasMatchingQuoteFinding(
                    existing, FindingType.DEADLINE_SHIFT, "request_source", shiftMessage.get().getContent())) {
                Message msg = shiftMessage.get();
                String itemKey = matchCatalogDescription(requestedImpactItems, msg.getContent());
                int shiftDays = 1;
                BigDecimal hours = BigDecimal.ZERO.setScale(2);
                BigDecimal cost = BigDecimal.ZERO.setScale(2);
                if (itemKey != null) {
                    var impact = impactCalculator.estimate(projectId, List.of(itemKey));
                    if (!impact.requiresUserInput()) {
                        shiftDays = Math.max(1, impact.deadlineShiftDays());
                        hours = impact.totalHours();
                        cost = impact.totalCost();
                    }
                }
                ObjectNode payload = objectMapper.createObjectNode();
                payload.put("deadline_item", deadlineItem.get().getValue());
                payload.put("request_source", msg.getContent());
                payload.put("estimated_day_shift", shiftDays);
                createdFindings.add(persistValidatedFinding(
                        project,
                        FindingType.DEADLINE_SHIFT,
                        new BigDecimal("0.870"),
                        payload,
                        hours,
                        cost,
                        shiftDays,
                        null,
                        List.of(msg.getId()),
                        agreementItems,
                        milestones,
                        messages));
            }
        }

        // 4. Implicit commitment detection (freelancer message accepting extra work + preceding client request).
        Optional<DeterministicChatTriager.TriagedCandidate> implicit = triage.candidates().stream()
                .filter(c -> "IMPLICIT_COMMITMENT".equals(c.suggestedCategory()))
                .findFirst();
        if (implicit.isPresent()) {
            DeterministicChatTriager.TriagedCandidate freelancerCand = implicit.get();
            String freelancerQuote = unwrap(freelancerCand.wrappedContent());
            if (!hasMatchingQuoteFinding(
                    existing, FindingType.IMPLICIT_COMMITMENT, "freelancer_message_quote", freelancerQuote)) {
                Optional<Message> precedingClient = messages.stream()
                        .filter(m -> m.getSender() == MessageSender.CLIENT
                                && !m.getSentAt().isAfter(freelancerCand.sentAt()))
                        .reduce((first, second) -> second);
                if (precedingClient.isPresent()) {
                    Message clientMsg = precedingClient.get();
                    ObjectNode payload = objectMapper.createObjectNode();
                    payload.put("freelancer_message_quote", freelancerQuote);
                    payload.put("client_request_quote", clientMsg.getContent());
                    createdFindings.add(persistValidatedFinding(
                            project,
                            FindingType.IMPLICIT_COMMITMENT,
                            new BigDecimal("0.860"),
                            payload,
                            BigDecimal.ZERO.setScale(2),
                            BigDecimal.ZERO.setScale(2),
                            0,
                            null,
                            List.of(clientMsg.getId(), freelancerCand.messageId()),
                            agreementItems,
                            milestones,
                            messages));
                }
            }
        }

        return new InvestigationOutcome(
                List.copyOf(createdFindings),
                triage.runningRevisionCount(),
                userQuestion != null,
                userQuestion);
    }

    @Transactional(readOnly = true)
    public HiddenBillResponse computeHiddenBill(Long projectId) {
        if (!projectRepository.existsById(projectId)) {
            throw new ResourceNotFoundException("Project not found: " + projectId);
        }
        List<Finding> findings = findingRepository.findByProjectIdOrderByIdAsc(projectId);
        BigDecimal totalHours = BigDecimal.ZERO.setScale(2);
        BigDecimal totalCost = BigDecimal.ZERO.setScale(2);
        int maxShift = 0;
        int count = 0;
        Map<FindingType, List<Finding>> byType = new EnumMap<>(FindingType.class);

        for (Finding finding : findings) {
            if (finding.getType() == FindingType.AMBIGUOUS || finding.getStatus() == FindingStatus.DISMISSED) {
                continue;
            }
            // Absorbed goodwill items are no longer unbilled extra work.
            if (finding.getResolvedStrategy() == com.scopepilot.backend.domain.enums.ResolvedStrategy.ABSORB_AND_LOG) {
                continue;
            }
            if (finding.getStatus() == FindingStatus.RESOLVED) {
                continue;
            }
            count++;
            if (finding.getEstimatedHours() != null) {
                totalHours = totalHours.add(finding.getEstimatedHours());
            }
            if (finding.getEstimatedCost() != null) {
                totalCost = totalCost.add(finding.getEstimatedCost());
            }
            if (finding.getDeadlineShiftDays() != null) {
                maxShift = Math.max(maxShift, finding.getDeadlineShiftDays());
            }
            byType.computeIfAbsent(finding.getType(), ignored -> new ArrayList<>()).add(finding);
        }

        List<HiddenBillResponse.TypeBreakdown> breakdown = new ArrayList<>();
        for (Map.Entry<FindingType, List<Finding>> entry : byType.entrySet()) {
            BigDecimal typeHours = BigDecimal.ZERO.setScale(2);
            BigDecimal typeCost = BigDecimal.ZERO.setScale(2);
            int typeMaxShift = 0;
            for (Finding f : entry.getValue()) {
                if (f.getEstimatedHours() != null) {
                    typeHours = typeHours.add(f.getEstimatedHours());
                }
                if (f.getEstimatedCost() != null) {
                    typeCost = typeCost.add(f.getEstimatedCost());
                }
                if (f.getDeadlineShiftDays() != null) {
                    typeMaxShift = Math.max(typeMaxShift, f.getDeadlineShiftDays());
                }
            }
            breakdown.add(new HiddenBillResponse.TypeBreakdown(
                    entry.getKey(), entry.getValue().size(), typeHours, typeCost, typeMaxShift));
        }

        return new HiddenBillResponse(
                projectId,
                totalHours,
                totalCost,
                maxShift,
                count,
                List.copyOf(breakdown),
                AuditDisclaimer.ESTIMATE_ONLY);
    }

    private Finding persistValidatedFinding(
            Project project,
            FindingType type,
            BigDecimal confidence,
            ObjectNode payload,
            BigDecimal estimatedHours,
            BigDecimal estimatedCost,
            int deadlineShiftDays,
            Long firstCrossingMessageId,
            List<Long> evidenceMessageIds,
            List<AgreementItem> agreementItems,
            List<PaymentMilestone> milestones,
            List<Message> messages) {
        EvidenceType evidenceType = evidenceValidator.validate(type, payload, confidence);
        evidenceValidator.validateAgainstProjectLedger(type, payload, agreementItems, milestones, messages);
        try {
            String payloadJson = objectMapper.writeValueAsString(payload);
            String idsJson = evidenceMessageIds == null || evidenceMessageIds.isEmpty()
                    ? null
                    : objectMapper.writeValueAsString(evidenceMessageIds);
            return findingRepository.save(Finding.builder()
                    .project(project)
                    .type(type)
                    .evidenceType(evidenceType)
                    .evidencePayload(payloadJson)
                    .confidence(confidence)
                    .estimatedHours(estimatedHours)
                    .estimatedCost(estimatedCost)
                    .deadlineShiftDays(deadlineShiftDays)
                    .firstCrossingMessageId(firstCrossingMessageId)
                    .evidenceMessageIds(idsJson)
                    .status(FindingStatus.OPEN)
                    .build());
        } catch (JacksonException exception) {
            throw new IllegalStateException("Finding evidence could not be serialized", exception);
        }
    }

    private boolean hasMatchingMilestoneFinding(List<Finding> findings, Long milestoneId) {
        return findings.stream()
                .filter(f -> f.getType() == FindingType.LATE_PAYMENT)
                .anyMatch(f -> {
                    try {
                        var node = objectMapper.readTree(f.getEvidencePayload());
                        return node.path("payment_milestone").path("id").asLong(-1) == milestoneId;
                    } catch (JacksonException exception) {
                        return false;
                    }
                });
    }

    private Optional<Finding> findByType(List<Finding> findings, FindingType type) {
        return findings.stream().filter(f -> f.getType() == type).findFirst();
    }

    private boolean needsRevisionUpdate(Finding existing, int latestRevisions) {
        try {
            var node = objectMapper.readTree(existing.getEvidencePayload());
            return node.path("revisions_used").asInt(0) < latestRevisions;
        } catch (JacksonException exception) {
            return false;
        }
    }

    private void updateExistingRevisionFinding(
            Finding existing,
            ObjectNode payload,
            List<Long> revMsgIds,
            ImpactCalculator.CalculationResult impact,
            Long crossingMessageId,
            List<AgreementItem> agreementItems,
            List<PaymentMilestone> milestones,
            List<Message> messages) {
        evidenceValidator.validate(FindingType.REVISION_OVERAGE, payload, existing.getConfidence());
        evidenceValidator.validateAgainstProjectLedger(
                FindingType.REVISION_OVERAGE, payload, agreementItems, milestones, messages);
        try {
            existing.setEvidencePayload(objectMapper.writeValueAsString(payload));
            existing.setEvidenceMessageIds(objectMapper.writeValueAsString(revMsgIds));
            existing.setFirstCrossingMessageId(crossingMessageId);
            existing.setEstimatedHours(impact.totalHours());
            existing.setEstimatedCost(impact.totalCost());
            existing.setDeadlineShiftDays(impact.deadlineShiftDays());
            findingRepository.save(existing);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Finding evidence could not be serialized", exception);
        }
    }

    private boolean hasMatchingQuoteFinding(
            List<Finding> findings, FindingType type, String jsonField, String quote) {
        String normalized = quote == null ? "" : quote.trim();
        return findings.stream()
                .filter(f -> f.getType() == type)
                .anyMatch(f -> {
                    try {
                        var node = objectMapper.readTree(f.getEvidencePayload());
                        return normalized.equalsIgnoreCase(node.path(jsonField).asText("").trim());
                    } catch (JacksonException exception) {
                        return false;
                    }
                });
    }

    private Optional<Integer> parseInteger(String value) {
        if (value == null) {
            return Optional.empty();
        }
        Matcher matcher = REVISION_COUNT_PATTERN.matcher(value);
        if (matcher.find()) {
            try {
                return Optional.of(Integer.parseInt(matcher.group(1)));
            } catch (NumberFormatException ignored) {
                return Optional.empty();
            }
        }
        return Optional.empty();
    }

    private String matchCatalogDescription(List<String> requestedImpactItems, String messageText) {
        String lower = messageText.toLowerCase(Locale.ROOT);
        if (lower.contains("admin dashboard") || lower.contains("dashboard admin")) {
            return "Simple admin dashboard module";
        }
        if (lower.contains("packaging mockup") || lower.contains("mockup kemasan")) {
            return "Additional packaging mockup";
        }
        if (lower.contains("vertical cutdown") || lower.contains("potongan vertikal") || lower.contains("reels")) {
            return "Extra 30s vertical cutdown";
        }
        if (lower.contains("section") || lower.contains("galeri") || lower.contains("gallery")) {
            return "Add 1 landing page section";
        }
        if (requestedImpactItems != null && !requestedImpactItems.isEmpty()) {
            return requestedImpactItems.getFirst();
        }
        return null;
    }

    private String unwrap(String wrapped) {
        if (wrapped == null) {
            return "";
        }
        return wrapped
                .replaceAll("^<<<BEGIN_UNTRUSTED_[A-Z_]+_DATA>>>\\R?", "")
                .replaceAll("\\R?<<<END_UNTRUSTED_[A-Z_]+_DATA>>>$", "")
                .replace("&lt;&lt;&lt;", "<<<")
                .replace("&gt;&gt;&gt;", ">>>")
                .trim();
    }

    public record InvestigationOutcome(
            List<Finding> createdFindings,
            int runningRevisionCount,
            boolean requiresUserInput,
            String userQuestion
    ) {
    }
}
