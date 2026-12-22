package com.scopepilot.backend.services.impl;

import com.scopepilot.backend.domain.dto.AgreementItemUpdateRequest;
import com.scopepilot.backend.domain.dto.AuditDisclaimer;
import com.scopepilot.backend.domain.entities.Action;
import com.scopepilot.backend.domain.entities.AgreementItem;
import com.scopepilot.backend.domain.entities.Message;
import com.scopepilot.backend.domain.entities.PaymentMilestone;
import com.scopepilot.backend.domain.entities.Project;
import com.scopepilot.backend.domain.entities.Reminder;
import com.scopepilot.backend.domain.enums.ActionTier;
import com.scopepilot.backend.domain.enums.AgreementItemType;
import com.scopepilot.backend.domain.enums.ConfirmationStatus;
import com.scopepilot.backend.domain.enums.PaymentStatus;
import com.scopepilot.backend.domain.enums.ReminderStatus;
import com.scopepilot.backend.domain.enums.ReminderType;
import com.scopepilot.backend.exceptions.InvalidRequestException;
import com.scopepilot.backend.exceptions.ResourceNotFoundException;
import com.scopepilot.backend.repositories.ActionRepository;
import com.scopepilot.backend.repositories.AgreementItemRepository;
import com.scopepilot.backend.repositories.MessageRepository;
import com.scopepilot.backend.repositories.PaymentMilestoneRepository;
import com.scopepilot.backend.repositories.ProjectRepository;
import com.scopepilot.backend.repositories.RateCardItemRepository;
import com.scopepilot.backend.repositories.ReminderRepository;
import com.scopepilot.backend.services.PhaseTwoService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class PhaseThreeToolSet {

    private final ProjectRepository projectRepository;
    private final AgreementItemRepository agreementItemRepository;
    private final PaymentMilestoneRepository paymentMilestoneRepository;
    private final MessageRepository messageRepository;
    private final RateCardItemRepository rateCardItemRepository;
    private final ReminderRepository reminderRepository;
    private final ActionRepository actionRepository;
    private final PhaseTwoService phaseTwoService;
    private final ImpactCalculator impactCalculator;
    private final ChangeOrderPdfGenerator changeOrderPdfGenerator;
    private final SandboxEmailSender sandboxEmailSender;
    private final DeadlineRescheduler deadlineRescheduler;

    public List<AgentTool> tools() {
        return List.of(
                tool("parse_document", ActionTier.T0, this::parseDocument),
                tool("extract_agreement", ActionTier.T0, this::extractAgreement),
                tool("read_chat_window", ActionTier.T0, this::readChatWindow),
                tool("query_ledger", ActionTier.T0, this::queryLedger),
                tool("match_clauses_batch", ActionTier.T0, this::matchClausesBatch),
                tool("estimate_impacts_batch", ActionTier.T0, this::estimateImpactsBatch),
                tool("ask_user", ActionTier.T0, this::askUser),
                tool("update_ledger", ActionTier.T1, this::updateLedger),
                tool("draft_change_order", ActionTier.T1, this::draftChangeOrder),
                tool("draft_message", ActionTier.T1, this::draftMessage),
                tool("schedule_reminder", ActionTier.T1, this::scheduleReminder),
                tool("send_email", ActionTier.T2, this::sendEmail),
                tool("finalize_change_order", ActionTier.T2, this::finalizeChangeOrder));
    }

    private AgentToolResult parseDocument(AgentToolContext context, Map<String, Object> arguments) {
        String text = context.request().documentText();
        if (text == null || text.isBlank()) {
            return new AgentToolResult("No document text was provided", Map.of("available", false));
        }
        context.observations().put("documentText", UntrustedDataEnvelope.wrap("DOCUMENT", text));
        return new AgentToolResult(
                "Document text accepted as untrusted data (" + text.length() + " characters)",
                Map.of("available", true, "characterCount", text.length()));
    }

    private AgentToolResult extractAgreement(AgentToolContext context, Map<String, Object> arguments) {
        return new AgentToolResult(
                "Automatic agreement extraction is not configured; user confirmation is required",
                Map.of("items", List.of(), "requiresUserInput", true),
                true,
                "Please review the document and enter or confirm deliverables, revision limits, price, milestones, and deadline.");
    }

    private AgentToolResult readChatWindow(AgentToolContext context, Map<String, Object> arguments) {
        String keyword = context.request().chatKeyword();
        List<Map<String, Object>> messages = messageRepository.findByProjectIdOrderBySentAtAsc(context.projectId())
                .stream()
                .filter(message -> keyword == null || keyword.isBlank()
                        || message.getContent().toLowerCase(Locale.ROOT)
                        .contains(keyword.toLowerCase(Locale.ROOT)))
                .map(message -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("sentAt", message.getSentAt());
                    row.put("sender", message.getSender().name());
                    row.put("content", UntrustedDataEnvelope.wrap("CHAT", message.getContent()));
                    return row;
                })
                .toList();
        context.observations().put("messages", messages);
        return new AgentToolResult("Read " + messages.size() + " chat messages as untrusted data",
                Map.of("messageCount", messages.size(), "messages", messages));
    }

    private AgentToolResult queryLedger(AgentToolContext context, Map<String, Object> arguments) {
        Project project = projectRepository.findById(context.projectId())
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + context.projectId()));
        List<Map<String, Object>> agreementItems = agreementItemRepository
                .findByProjectIdOrderByIdAsc(context.projectId()).stream()
                .map(item -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", item.getId());
                    row.put("type", item.getType().name());
                    row.put("value", UntrustedDataEnvelope.wrap("CONTRACT", item.getValue()));
                    row.put("sourceQuote", UntrustedDataEnvelope.wrap("CONTRACT", item.getSourceQuote()));
                    row.put("confirmationStatus", item.getConfirmationStatus().name());
                    row.put("revisionsUsed", item.getRevisionsUsed());
                    return row;
                })
                .toList();
        LocalDate today = LocalDate.now();
        List<Map<String, Object>> milestones = paymentMilestoneRepository
                .findByProjectIdOrderByIdAsc(context.projectId()).stream()
                .map(milestone -> milestoneData(milestone, today))
                .toList();
        Map<String, Object> ledger = new LinkedHashMap<>();
        ledger.put("projectId", project.getId());
        ledger.put("hourlyRate", project.getHourlyRate());
        ledger.put("agreementItems", agreementItems);
        ledger.put("paymentMilestones", milestones);
        ledger.put("standardHourCatalog", rateCardItemRepository.findByProjectIdOrderByIdAsc(context.projectId())
                .stream()
                .map(item -> Map.of(
                        "category", item.getCategory(),
                        "description", item.getDescription(),
                        "standardHours", item.getStandardHours()))
                .toList());
        context.observations().put("ledger", ledger);
        return new AgentToolResult(
                "Read " + agreementItems.size() + " agreement items and " + milestones.size() + " milestones",
                ledger);
    }

    private Map<String, Object> milestoneData(PaymentMilestone milestone, LocalDate today) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", milestone.getId());
        row.put("name", milestone.getMilestoneName());
        row.put("amount", milestone.getAmount());
        row.put("dueDate", milestone.getDueDate());
        row.put("status", milestone.getStatus().name());
        row.put("overdueDays", milestone.getStatus() == PaymentStatus.UNPAID
                ? impactCalculator.overdueDays(milestone.getDueDate(), today)
                : 0);
        return row;
    }

    private AgentToolResult matchClausesBatch(AgentToolContext context, Map<String, Object> arguments) {
        List<?> messages = (List<?>) context.observations().getOrDefault("messages", List.of());
        List<?> agreementItems = context.observations().containsKey("ledger")
                ? (List<?>) ((Map<?, ?>) context.observations().get("ledger")).get("agreementItems")
                : List.of();
        boolean hasAmbiguousTerms = agreementItems.stream()
                .filter(Map.class::isInstance)
                .map(Map.class::cast)
                .anyMatch(item -> ConfirmationStatus.AMBIGUOUS.name().equals(item.get("confirmationStatus")));
        if (!messages.isEmpty()) {
            String question = hasAmbiguousTerms
                    ? "Please resolve the ambiguous agreement terms before classifying chat requests."
                    : "The clause matcher is a stub; please identify which imported client messages require review.";
            context.observations().put("needsUserInput", true);
            context.observations().put("userQuestion", question);
            return new AgentToolResult(
                    "No automated clause classification was made; human review is required",
                    Map.of("candidateCount", 0, "requiresUserInput", true),
                    true,
                    question);
        }
        return new AgentToolResult("No chat messages were available for clause matching",
                Map.of("candidateCount", 0, "requiresUserInput", hasAmbiguousTerms),
                hasAmbiguousTerms,
                hasAmbiguousTerms ? "Please resolve the ambiguous agreement terms before analysis." : null);
    }

    private AgentToolResult estimateImpactsBatch(AgentToolContext context, Map<String, Object> arguments) {
        List<String> requestedItems = context.request().impactItems() == null
                ? List.of()
                : context.request().impactItems();
        if (requestedItems.isEmpty()) {
            return new AgentToolResult("No impact items were supplied; no numeric estimate was invented",
                    Map.of("itemCount", 0, "estimatedHours", 0, "estimatedCost", 0, "deadlineShiftDays", 0));
        }
        var calculation = impactCalculator.estimate(context.projectId(), requestedItems);
        if (calculation.requiresUserInput()) {
            context.observations().put("needsUserInput", true);
            context.observations().put("userQuestion", calculation.question());
            return new AgentToolResult("Impact estimate requires user input",
                    Map.of("requiresUserInput", true, "question", calculation.question()),
                    true,
                    calculation.question());
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("items", calculation.items());
        result.put("estimatedHours", calculation.totalHours());
        result.put("estimatedCost", calculation.totalCost());
        result.put("deadlineShiftDays", calculation.deadlineShiftDays());
        result.put("shiftedDeadline", calculation.shiftedDeadline());
        context.observations().put("impacts", result);
        return new AgentToolResult("Calculated impact from the project catalog and hourly rate", result);
    }

    private AgentToolResult askUser(AgentToolContext context, Map<String, Object> arguments) {
        String question = context.observations().get("userQuestion") instanceof String knownQuestion
                ? knownQuestion
                : stringArgument(arguments, "question", "Please provide the missing project information.");
        context.observations().put("askedUser", true);
        return new AgentToolResult("Waiting for user clarification", Map.of("question", question), true, question);
    }

    private AgentToolResult updateLedger(AgentToolContext context, Map<String, Object> arguments) {
        long itemId = longArgument(arguments, "agreementItemId");
        AgreementItem item = agreementItemRepository.findByIdAndProjectId(itemId, context.projectId())
                .orElseThrow(() -> new ResourceNotFoundException("Agreement item not found: " + itemId));
        AgreementItemType type = enumArgument(arguments, "type", AgreementItemType.class, item.getType());
        ConfirmationStatus confirmation = enumArgument(
                arguments, "confirmationStatus", ConfirmationStatus.class, item.getConfirmationStatus());
        Integer revisionsUsed = arguments.containsKey("revisionsUsed")
                ? Math.toIntExact(longArgument(arguments, "revisionsUsed"))
                : item.getRevisionsUsed();
        var request = new AgreementItemUpdateRequest(
                type,
                stringArgument(arguments, "value", item.getValue()),
                stringArgument(arguments, "sourceQuote", item.getSourceQuote()),
                item.getPage(),
                confirmation,
                revisionsUsed);
        var updated = phaseTwoService.updateAgreementItem(context.projectId(), itemId, request);
        return new AgentToolResult("Updated agreement item " + updated.id(),
                Map.of("agreementItemId", updated.id(), "confirmationStatus", updated.confirmationStatus().name()));
    }

    private AgentToolResult draftChangeOrder(AgentToolContext context, Map<String, Object> arguments) {
        if (arguments.get("actionId") instanceof Number actionNumber) {
            Action action = actionRepository.findWithProjectById(actionNumber.longValue())
                    .orElseThrow(() -> new ResourceNotFoundException("Action not found: " + actionNumber.longValue()));
            byte[] pdf = changeOrderPdfGenerator.generate(action, false);
            return new AgentToolResult(
                    "Generated draft change order PDF (" + pdf.length + " bytes)",
                    Map.of("executed", true,
                            "pdfSizeBytes", pdf.length,
                            "draft", action.getDraftContent() == null ? "" : action.getDraftContent(),
                            "disclaimer", AuditDisclaimer.ESTIMATE_ONLY));
        }
        Object impacts = context.observations().getOrDefault("impacts", Map.of());
        return new AgentToolResult(
                "Drafted a non-binding change order outline",
                Map.of("draft", "Change order draft — review scope, estimate, price, and schedule before use.",
                        "impact", impacts,
                        "disclaimer", AuditDisclaimer.ESTIMATE_ONLY));
    }

    private AgentToolResult draftMessage(AgentToolContext context, Map<String, Object> arguments) {
        String tone = stringArgument(arguments, "tone", "NEUTRAL");
        String strategy = stringArgument(arguments, "strategy", "");
        String draft = arguments.get("draftContent") instanceof String custom && !custom.isBlank()
                ? custom
                : composeGuidedReply(tone, strategy);
        return new AgentToolResult("Drafted a client reply for user review",
                Map.of("executed", true, "tone", tone, "draft", draft, "disclaimer", AuditDisclaimer.ESTIMATE_ONLY));
    }

    private AgentToolResult scheduleReminder(AgentToolContext context, Map<String, Object> arguments) {
        ReminderType type = enumArgument(arguments, "type", ReminderType.class, ReminderType.FOLLOW_UP);
        LocalDateTime scheduledAt;
        if (arguments.get("scheduledAt") instanceof String value) {
            try {
                scheduledAt = LocalDateTime.parse(value);
            } catch (java.time.format.DateTimeParseException exception) {
                throw new InvalidRequestException("scheduledAt must use ISO local date-time format");
            }
        } else {
            scheduledAt = LocalDateTime.now().plusDays(1);
        }
        Project project = projectRepository.findById(context.projectId())
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + context.projectId()));
        Reminder reminder = reminderRepository.save(Reminder.builder()
                .project(project)
                .type(type)
                .scheduledAt(scheduledAt)
                .status(ReminderStatus.SCHEDULED)
                .build());
        return new AgentToolResult("Scheduled internal reminder " + reminder.getId(),
                Map.of("reminderId", reminder.getId(), "scheduledAt", scheduledAt.toString()));
    }

    private AgentToolResult sendEmail(AgentToolContext context, Map<String, Object> arguments) {
        String recipientEmail = stringArgument(arguments, "recipientEmail", "client@example.com");
        String recipientPhone = arguments.get("recipientPhone") instanceof String phone ? phone : null;
        String body = stringArgument(arguments, "draftContent", "ScopePilot update attached for review.");
        String subject = stringArgument(arguments, "subject", "Project Scope & Schedule Update");
        Integer simulatedFailures = arguments.get("simulateEmailFailures") instanceof Number n ? n.intValue() : null;

        SandboxEmailSender.EmailSendResult result = sandboxEmailSender.sendWithSingleRetry(
                recipientEmail, recipientPhone, subject, body, simulatedFailures);
        if (result.sent()) {
            return new AgentToolResult(
                    "Sent email via " + result.provider() + " in " + result.attempts() + " attempt(s)",
                    Map.of("sent", true,
                            "executed", true,
                            "attempts", result.attempts(),
                            "provider", result.provider(),
                            "disclaimer", AuditDisclaimer.ESTIMATE_ONLY));
        }

        Map<String, Object> fallbackData = new LinkedHashMap<>();
        fallbackData.put("sent", false);
        fallbackData.put("executed", false);
        fallbackData.put("attempts", result.attempts());
        fallbackData.put("provider", result.provider());
        fallbackData.put("fallbackChannel", "WHATSAPP_WA_ME");
        fallbackData.put("waMeUrl", result.waMeUrl());
        fallbackData.put("copyPasteText", result.copyPasteText());
        fallbackData.put("errorMessage", result.errorMessage());
        fallbackData.put("disclaimer", AuditDisclaimer.ESTIMATE_ONLY);
        return new AgentToolResult(
                "Email delivery failed after 1 retry; prepared wa.me fallback",
                fallbackData);
    }

    private AgentToolResult finalizeChangeOrder(AgentToolContext context, Map<String, Object> arguments) {
        long actionId = longArgument(arguments, "actionId");
        Action action = actionRepository.findWithProjectById(actionId)
                .orElseThrow(() -> new ResourceNotFoundException("Action not found: " + actionId));
        byte[] pdf = changeOrderPdfGenerator.generate(action, true);
        DeadlineRescheduler.RescheduleResult reschedule = deadlineRescheduler.applyChangeOrder(action.getFinding());

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("finalized", true);
        result.put("executed", true);
        result.put("pdfSizeBytes", pdf.length);
        result.put("rescheduledReminders", reschedule.rescheduledReminders());
        if (reschedule.updatedDeadline() != null) {
            result.put("updatedDeadline", reschedule.updatedDeadline());
        }
        result.put("disclaimer", AuditDisclaimer.ESTIMATE_ONLY);
        return new AgentToolResult(
                "Finalized change order PDF (" + pdf.length + " bytes) and updated schedule",
                result);
    }

    private String composeGuidedReply(String tone, String strategy) {
        String base = switch (tone.toUpperCase(Locale.ROOT)) {
            case "WARM" -> "Thanks for sharing this request. I'd be happy to align on how we include it.";
            case "FIRM" -> "Thanks for the request. This falls outside the confirmed scope; let's approve a change order before starting.";
            default -> "Thanks for the request. Let's align it with the confirmed scope and agree on any additional work before proceeding.";
        };
        if (strategy != null && !strategy.isBlank()) {
            return "[" + strategy.toUpperCase(Locale.ROOT) + "] " + base;
        }
        return base;
    }

    private AgentTool tool(String name, ActionTier tier, AgentToolHandler handler) {
        return new FunctionalAgentTool(name, tier, handler);
    }

    private String stringArgument(Map<String, Object> arguments, String key, String fallback) {
        Object value = arguments.get(key);
        return value instanceof String text && !text.isBlank() ? text : fallback;
    }

    private long longArgument(Map<String, Object> arguments, String key) {
        Object value = arguments.get(key);
        if (value instanceof Number number && number.longValue() >= 0) {
            return number.longValue();
        }
        throw new InvalidRequestException(key + " must be a non-negative number");
    }

    private <T extends Enum<T>> T enumArgument(
            Map<String, Object> arguments, String key, Class<T> enumType, T fallback) {
        String value = stringArgument(arguments, key, fallback.name());
        try {
            return Enum.valueOf(enumType, value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new InvalidRequestException(key + " is not a supported value");
        }
    }
}
