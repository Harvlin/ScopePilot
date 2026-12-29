package com.scopepilot.backend.validators;

import tools.jackson.databind.JsonNode;
import com.scopepilot.backend.domain.entities.AgreementItem;
import com.scopepilot.backend.domain.entities.Message;
import com.scopepilot.backend.domain.entities.PaymentMilestone;
import com.scopepilot.backend.domain.enums.AgreementItemType;
import com.scopepilot.backend.domain.enums.ConfirmationStatus;
import com.scopepilot.backend.domain.enums.EvidenceType;
import com.scopepilot.backend.domain.enums.FindingType;
import com.scopepilot.backend.domain.enums.PaymentStatus;
import com.scopepilot.backend.exceptions.EvidenceValidationException;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class FindingEvidenceValidator {

    private static final BigDecimal MIN_CONFIDENCE = new BigDecimal("0.700");
    private static final Pattern REVISION_INT = Pattern.compile("(\\d+)");

    public void validateAgainstProjectLedger(
            FindingType type,
            JsonNode payload,
            List<AgreementItem> agreementItems,
            List<PaymentMilestone> milestones,
            List<Message> messages) {
        if (type == FindingType.AMBIGUOUS || payload == null || !payload.isObject()) {
            return;
        }
        switch (type) {
            case OUT_OF_SCOPE -> {
                if (agreementItems != null && !agreementItems.isEmpty()) {
                    List<String> knownDeliverables = agreementItems.stream()
                            .filter(i -> i.getType() == AgreementItemType.DELIVERABLE)
                            .map(i -> i.getValue().trim().toLowerCase(Locale.ROOT))
                            .toList();
                    if (!knownDeliverables.isEmpty()) {
                        boolean matchesDb = false;
                        for (JsonNode d : payload.path("related_deliverables")) {
                            String candidate = d.asText("").trim().toLowerCase(Locale.ROOT);
                            if (knownDeliverables.stream().anyMatch(k -> k.contains(candidate) || candidate.contains(k))) {
                                matchesDb = true;
                                break;
                            }
                        }
                        if (!matchesDb) {
                            throw new EvidenceValidationException(
                                    "related_deliverables must reference an agreement deliverable stored in the project ledger");
                        }
                    }
                }
            }
            case REVISION_OVERAGE -> {
                if (agreementItems != null) {
                    Optional<AgreementItem> limitItem = agreementItems.stream()
                            .filter(i -> i.getType() == AgreementItemType.REVISION_LIMIT)
                            .findFirst();
                    if (limitItem.isPresent()) {
                        AgreementItem item = limitItem.get();
                        if (item.getConfirmationStatus() == ConfirmationStatus.AMBIGUOUS) {
                            throw new EvidenceValidationException(
                                    "Cannot confirm REVISION_OVERAGE while revision_limit is AMBIGUOUS");
                        }
                        Matcher m = REVISION_INT.matcher(item.getValue() == null ? "" : item.getValue());
                        if (m.find()) {
                            int ledgerLimit = Integer.parseInt(m.group(1));
                            int claimedLimit = payload.path("revision_limit").asInt(-1);
                            int claimedUsed = payload.path("revisions_used").asInt(-1);
                            if (claimedLimit != ledgerLimit || claimedUsed <= ledgerLimit) {
                                throw new EvidenceValidationException(
                                        "REVISION_OVERAGE must match the ledger revision_limit (" + ledgerLimit + ")");
                            }
                        }
                    }
                }
            }
            case LATE_PAYMENT -> {
                if (milestones != null && !milestones.isEmpty()) {
                    JsonNode ms = payload.path("payment_milestone");
                    long msId = ms.path("id").asLong(-1);
                    String msName = ms.path("milestone_name").asText("");
                    LocalDate dueDate = LocalDate.parse(ms.path("due_date").asText());
                    LocalDate currentDate = LocalDate.parse(payload.path("current_date").asText());
                    boolean matchesUnpaid = milestones.stream().anyMatch(m ->
                            (msId > 0 ? m.getId().equals(msId)
                                    : msName.isBlank() || m.getMilestoneName().equalsIgnoreCase(msName))
                                    && m.getStatus() == PaymentStatus.UNPAID
                                    && m.getDueDate().equals(dueDate)
                                    && currentDate.isAfter(m.getDueDate()));
                    if (!matchesUnpaid) {
                        throw new EvidenceValidationException(
                                "LATE_PAYMENT must cite an UNPAID overdue milestone from the project ledger");
                    }
                }
            }
            case DEADLINE_SHIFT -> {
                if (agreementItems != null && !agreementItems.isEmpty()) {
                    boolean hasDeadline = agreementItems.stream()
                            .anyMatch(i -> i.getType() == AgreementItemType.DEADLINE);
                    if (!hasDeadline) {
                        throw new EvidenceValidationException(
                                "DEADLINE_SHIFT requires a DEADLINE item in the project ledger");
                    }
                }
            }
            case IMPLICIT_COMMITMENT -> {
                // Quote non-emptiness already validated; optional DB message trace stays supported.
            }
            case AMBIGUOUS -> { }
        }
    }

    public Optional<String> missingEvidenceQuestion(FindingType type, JsonNode payload) {
        if (payload == null || !payload.isObject() || type == FindingType.AMBIGUOUS) {
            return Optional.empty();
        }
        return switch (type) {
            case OUT_OF_SCOPE -> missingText(payload, "message_quote")
                    .or(() -> missingArray(payload, "related_deliverables"))
                    .map(field -> "Please provide missing evidence (" + field + ") for this out-of-scope finding.");
            case REVISION_OVERAGE -> missingText(payload, "message_quote")
                    .or(() -> missingField(payload, "revision_limit"))
                    .or(() -> missingField(payload, "revisions_used"))
                    .map(field -> "Please provide missing evidence (" + field + ") for this revision-overage finding.");
            case LATE_PAYMENT -> {
                JsonNode milestone = payload.get("payment_milestone");
                if (milestone == null) {
                    yield Optional.of("Which payment milestone should be checked?");
                }
                if (!milestone.isObject()) {
                    yield Optional.empty();
                }
                yield missingText(milestone, "status")
                        .or(() -> missingText(milestone, "due_date"))
                        .or(() -> missingText(payload, "current_date"))
                        .map(ignored -> "Please provide the milestone status, due date, and current date.");
            }
            case DEADLINE_SHIFT -> missingField(payload, "deadline_item")
                    .or(() -> missingText(payload, "request_source"))
                    .or(() -> missingField(payload, "estimated_day_shift"))
                    .map(field -> "Please provide missing evidence (" + field + ") for this deadline-shift finding.");
            case IMPLICIT_COMMITMENT -> missingText(payload, "freelancer_message_quote")
                    .or(() -> missingText(payload, "client_request_quote"))
                    .map(field -> "Please provide missing evidence (" + field + ") for this implicit-commitment finding.");
            case AMBIGUOUS -> Optional.empty();
        };
    }

    public EvidenceType validate(FindingType type, JsonNode payload, BigDecimal confidence) {
        if (payload == null || !payload.isObject()) {
            throw new EvidenceValidationException("Evidence payload must be a JSON object");
        }
        if (type == FindingType.AMBIGUOUS) {
            requireText(payload, "question");
            String candidate = requiredText(payload, "candidate_type");
            FindingType candidateType = parseType(candidate);
            if (candidateType == FindingType.AMBIGUOUS) {
                throw new EvidenceValidationException("candidate_type must be a concrete finding type");
            }
            return null;
        }
        if (confidence.compareTo(MIN_CONFIDENCE) < 0) {
            throw new EvidenceValidationException("Low-confidence candidates must be submitted as AMBIGUOUS");
        }

        switch (type) {
            case OUT_OF_SCOPE -> {
                requireText(payload, "message_quote");
                JsonNode deliverables = payload.get("related_deliverables");
                if (deliverables == null || !deliverables.isArray() || deliverables.isEmpty()) {
                    throw new EvidenceValidationException("related_deliverables must contain at least one item");
                }
                for (JsonNode deliverable : deliverables) {
                    if (!deliverable.isTextual() || deliverable.asText().isBlank()) {
                        throw new EvidenceValidationException("related_deliverables items must be non-empty strings");
                    }
                }
                return EvidenceType.OUT_OF_SCOPE;
            }
            case REVISION_OVERAGE -> {
                requireText(payload, "message_quote");
                int limit = requireInteger(payload, "revision_limit");
                int used = requireInteger(payload, "revisions_used");
                if (used <= limit) {
                    throw new EvidenceValidationException("revisions_used must exceed revision_limit");
                }
                return EvidenceType.REVISION_OVERAGE;
            }
            case LATE_PAYMENT -> {
                JsonNode milestone = payload.get("payment_milestone");
                if (milestone == null || !milestone.isObject()
                        || !"UNPAID".equalsIgnoreCase(requiredText(milestone, "status"))) {
                    throw new EvidenceValidationException("payment_milestone must identify an unpaid milestone");
                }
                LocalDate dueDate = requireDate(milestone, "due_date");
                LocalDate currentDate = requireDate(payload, "current_date");
                if (!currentDate.isAfter(dueDate)) {
                    throw new EvidenceValidationException("current_date must be later than the milestone due_date");
                }
                return EvidenceType.LATE_PAYMENT;
            }
            case DEADLINE_SHIFT -> {
                JsonNode deadlineItem = payload.get("deadline_item");
                if (deadlineItem == null || (deadlineItem.isTextual() && deadlineItem.asText().isBlank())
                        || (!deadlineItem.isTextual() && !deadlineItem.isObject())) {
                    throw new EvidenceValidationException("deadline_item must be a non-empty string or object");
                }
                if (deadlineItem.isObject()
                        && !deadlineItem.hasNonNull("id")
                        && !hasNonEmptyText(deadlineItem, "value")
                        && !hasNonEmptyText(deadlineItem, "source_quote")) {
                    throw new EvidenceValidationException(
                            "deadline_item objects must include an id, value, or source_quote");
                }
                requireText(payload, "request_source");
                if (requireInteger(payload, "estimated_day_shift") == 0) {
                    throw new EvidenceValidationException("estimated_day_shift must be non-zero");
                }
                return EvidenceType.DEADLINE_SHIFT;
            }
            case IMPLICIT_COMMITMENT -> {
                requireText(payload, "freelancer_message_quote");
                requireText(payload, "client_request_quote");
                return EvidenceType.IMPLICIT_COMMITMENT;
            }
            case AMBIGUOUS -> throw new IllegalStateException("Handled above");
        }
        throw new EvidenceValidationException("Unsupported finding type: " + type);
    }

    private void requireText(JsonNode object, String field) {
        requiredText(object, field);
    }

    private Optional<String> missingText(JsonNode object, String field) {
        JsonNode value = object.get(field);
        return value == null || (value.isTextual() && value.asText().isBlank())
                ? Optional.of(field)
                : Optional.empty();
    }

    private Optional<String> missingField(JsonNode object, String field) {
        return object.hasNonNull(field) ? Optional.empty() : Optional.of(field);
    }

    private Optional<String> missingArray(JsonNode object, String field) {
        JsonNode value = object.get(field);
        return value == null || (value.isArray() && value.isEmpty())
                ? Optional.of(field)
                : Optional.empty();
    }

    private String requiredText(JsonNode object, String field) {
        JsonNode value = object.get(field);
        if (value == null || !value.isTextual() || value.asText().isBlank()) {
            throw new EvidenceValidationException(field + " must be a non-empty string");
        }
        return value.asText().trim();
    }

    private int requireInteger(JsonNode object, String field) {
        JsonNode value = object.get(field);
        if (value == null || !value.isIntegralNumber() || !value.canConvertToInt() || value.intValue() < 0) {
            throw new EvidenceValidationException(field + " must be a non-negative integer");
        }
        return value.intValue();
    }

    private boolean hasNonEmptyText(JsonNode object, String field) {
        JsonNode value = object.get(field);
        return value != null && value.isTextual() && !value.asText().isBlank();
    }

    private LocalDate requireDate(JsonNode object, String field) {
        String value = requiredText(object, field);
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException exception) {
            throw new EvidenceValidationException(field + " must use ISO date format (YYYY-MM-DD)");
        }
    }

    private FindingType parseType(String value) {
        try {
            return FindingType.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new EvidenceValidationException("candidate_type is not a supported finding type");
        }
    }
}
