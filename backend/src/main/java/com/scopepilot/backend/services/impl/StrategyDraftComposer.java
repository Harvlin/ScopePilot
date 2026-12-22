package com.scopepilot.backend.services.impl;

import com.scopepilot.backend.domain.dto.AuditDisclaimer;
import com.scopepilot.backend.domain.entities.Finding;
import com.scopepilot.backend.domain.enums.ActionType;
import com.scopepilot.backend.domain.enums.FindingType;
import com.scopepilot.backend.domain.enums.MessageTone;
import com.scopepilot.backend.domain.enums.ResolvedStrategy;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Locale;

@Component
public class StrategyDraftComposer {

    public String compose(
            Finding finding,
            ActionType actionType,
            ResolvedStrategy strategy,
            MessageTone tone) {
        MessageTone effectiveTone = tone == null ? MessageTone.NEUTRAL : tone;
        return switch (actionType) {
            case DRAFT_CHANGE_ORDER, FINALIZE_CHANGE_ORDER -> composeChangeOrderDraft(finding, strategy);
            case DRAFT_MESSAGE, SEND_EMAIL -> composeMessageDraft(finding, strategy, effectiveTone);
            case UPDATE_LEDGER -> composeLedgerNote(finding, strategy);
            case SCHEDULE_REMINDER -> "Scheduled follow-up reminder for finding #" + finding.getId()
                    + " (" + finding.getType().name() + ").";
        };
    }

    private String composeChangeOrderDraft(Finding finding, ResolvedStrategy strategy) {
        String cost = formatRupiah(finding.getEstimatedCost());
        String hours = finding.getEstimatedHours() == null ? "0.00" : finding.getEstimatedHours().toPlainString();
        String strategyLine = strategy == ResolvedStrategy.POLITELY_RESET
                ? "Includes a goodwill discount note per Politely Reset strategy.\n"
                : "";
        return "Change Order for " + finding.getProject().getName() + "\n"
                + "Finding: " + finding.getType().name() + "\n"
                + strategyLine
                + "Additional Effort: " + hours + " hours\n"
                + "Additional Fee: " + cost + "\n"
                + "Schedule Impact: +" + finding.getDeadlineShiftDays() + " day(s)\n"
                + AuditDisclaimer.ESTIMATE_ONLY;
    }

    private String composeMessageDraft(Finding finding, ResolvedStrategy strategy, MessageTone tone) {
        String client = finding.getProject().getClientName();
        String opener = switch (tone) {
            case WARM -> "Hi " + client + ", thanks so much for sharing the latest update!";
            case FIRM -> "Hi " + client + ", thank you for the request.";
            case NEUTRAL -> "Hi " + client + ", thank you for reaching out with this request.";
        };

        String body;
        if (finding.getType() == FindingType.IMPLICIT_COMMITMENT && strategy != null) {
            body = switch (strategy) {
                case ABSORB_AND_LOG ->
                        "I'm happy to absorb this extra item as a one-time goodwill exception and log it in our project ledger so our scope baseline remains clear going forward.";
                case LIGHTLY_NEGOTIATE ->
                        "To keep our timeline and budget balanced, we can either swap this item with an existing lower-priority deliverable or treat it as a small add-on ("
                                + formatImpact(finding) + ").";
                case POLITELY_RESET ->
                        "I initially said yes casually in chat, and after checking our confirmed agreement this falls outside the baseline scope ("
                                + formatImpact(finding)
                                + "). I've prepared a short change order with a small goodwill adjustment so we can align cleanly before proceeding.";
            };
        } else if (finding.getType() == FindingType.LATE_PAYMENT) {
            body = "This is a friendly reminder regarding the overdue project milestone payment. Please let me know once the transfer is scheduled so we can keep handover on track.";
        } else {
            body = "After checking our confirmed agreement, this request sits outside the agreed scope ("
                    + formatImpact(finding)
                    + "). I've prepared a change order so we can confirm the updated scope, fee, and schedule before starting.";
        }

        String closer = switch (tone) {
            case WARM -> "Let me know what works best for you!";
            case FIRM -> "Please confirm how you would like to proceed before I start on this item.";
            case NEUTRAL -> "Please let me know how you would like to proceed.";
        };

        return opener + " " + body + " " + closer + "\n(" + AuditDisclaimer.ESTIMATE_ONLY + ")";
    }

    private String composeLedgerNote(Finding finding, ResolvedStrategy strategy) {
        if (strategy == ResolvedStrategy.ABSORB_AND_LOG) {
            return "Goodwill one-time exception logged for finding #" + finding.getId()
                    + " (scope baseline unchanged).";
        }
        return "Ledger update note for finding #" + finding.getId()
                + " (" + finding.getType().name() + ").";
    }

    private String formatImpact(Finding finding) {
        String hours = finding.getEstimatedHours() == null ? "0" : finding.getEstimatedHours().toPlainString();
        return "+" + hours + "h, " + formatRupiah(finding.getEstimatedCost())
                + ", +" + finding.getDeadlineShiftDays() + " day(s)";
    }

    private String formatRupiah(BigDecimal amount) {
        if (amount == null) {
            return "Rp0";
        }
        NumberFormat format = NumberFormat.getNumberInstance(Locale.US);
        format.setMaximumFractionDigits(0);
        return "Rp" + format.format(amount);
    }
}
