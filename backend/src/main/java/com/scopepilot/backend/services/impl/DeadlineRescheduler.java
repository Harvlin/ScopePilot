package com.scopepilot.backend.services.impl;

import com.scopepilot.backend.domain.dto.ReminderResponse;
import com.scopepilot.backend.domain.entities.AgreementItem;
import com.scopepilot.backend.domain.entities.Finding;
import com.scopepilot.backend.domain.entities.PaymentMilestone;
import com.scopepilot.backend.domain.entities.Reminder;
import com.scopepilot.backend.domain.enums.AgreementItemType;
import com.scopepilot.backend.domain.enums.ConfirmationStatus;
import com.scopepilot.backend.domain.enums.PaymentStatus;
import com.scopepilot.backend.domain.enums.ReminderStatus;
import com.scopepilot.backend.mappers.ReminderMapper;
import com.scopepilot.backend.repositories.AgreementItemRepository;
import com.scopepilot.backend.repositories.PaymentMilestoneRepository;
import com.scopepilot.backend.repositories.ReminderRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Component
public class DeadlineRescheduler {

    private final AgreementItemRepository agreementItemRepository;
    private final ReminderRepository reminderRepository;
    private final PaymentMilestoneRepository paymentMilestoneRepository;
    private final ImpactCalculator impactCalculator;
    private final ReminderMapper reminderMapper;

    @Autowired
    public DeadlineRescheduler(
            AgreementItemRepository agreementItemRepository,
            ReminderRepository reminderRepository,
            PaymentMilestoneRepository paymentMilestoneRepository,
            ImpactCalculator impactCalculator,
            ReminderMapper reminderMapper) {
        this.agreementItemRepository = agreementItemRepository;
        this.reminderRepository = reminderRepository;
        this.paymentMilestoneRepository = paymentMilestoneRepository;
        this.impactCalculator = impactCalculator;
        this.reminderMapper = reminderMapper;
    }

    public DeadlineRescheduler(
            AgreementItemRepository agreementItemRepository,
            ReminderRepository reminderRepository,
            ImpactCalculator impactCalculator,
            ReminderMapper reminderMapper) {
        this(agreementItemRepository, reminderRepository, null, impactCalculator, reminderMapper);
    }

    @Transactional
    public RescheduleResult applyChangeOrder(Finding finding) {
        Long projectId = finding.getProject().getId();
        int shiftDays = finding.getDeadlineShiftDays() == null ? 0 : finding.getDeadlineShiftDays();
        BigDecimal extraCost = finding.getEstimatedCost() == null ? BigDecimal.ZERO : finding.getEstimatedCost();

        List<AgreementItem> items = agreementItemRepository.findByProjectIdOrderByIdAsc(projectId);
        LocalDate updatedDeadline = null;
        if (shiftDays > 0) {
            Optional<AgreementItem> deadlineItem = items.stream()
                    .filter(item -> item.getType() == AgreementItemType.DEADLINE)
                    .findFirst();
            if (deadlineItem.isPresent()) {
                AgreementItem item = deadlineItem.get();
                LocalDate current = parseIsoDate(item.getValue());
                if (current != null) {
                    updatedDeadline = impactCalculator.shiftDeadline(current, shiftDays);
                    item.setValue(updatedDeadline.toString());
                    item.setConfirmationStatus(ConfirmationStatus.CONFIRMED);
                    agreementItemRepository.save(item);
                }
            }
        }

        if (extraCost.signum() > 0) {
            items.stream()
                    .filter(item -> item.getType() == AgreementItemType.PRICE)
                    .findFirst()
                    .ifPresent(priceItem -> {
                        priceItem.setValue(addCostToPriceValue(priceItem.getValue(), extraCost));
                        agreementItemRepository.save(priceItem);
                    });
        }

        if (paymentMilestoneRepository != null && (extraCost.signum() > 0 || shiftDays > 0)) {
            List<PaymentMilestone> milestones = paymentMilestoneRepository.findByProjectIdOrderByIdAsc(projectId);
            PaymentMilestone targetUnpaid = null;
            LocalDate today = LocalDate.now();
            for (PaymentMilestone ms : milestones) {
                if (ms.getStatus() == PaymentStatus.UNPAID) {
                    targetUnpaid = ms;
                    if (shiftDays > 0 && !ms.getDueDate().isBefore(today)) {
                        ms.setDueDate(impactCalculator.shiftDeadline(ms.getDueDate(), shiftDays));
                    }
                }
            }
            if (extraCost.signum() > 0) {
                if (targetUnpaid != null) {
                    targetUnpaid.setAmount(targetUnpaid.getAmount().add(extraCost));
                } else {
                    LocalDate due = updatedDeadline != null
                            ? updatedDeadline
                            : today.plusDays(Math.max(1, shiftDays));
                    milestones.add(PaymentMilestone.builder()
                            .project(finding.getProject())
                            .milestoneName("Change Order Add-On (Finding #" + finding.getId() + ")")
                            .amount(extraCost)
                            .dueDate(due)
                            .status(PaymentStatus.UNPAID)
                            .build());
                }
            }
            paymentMilestoneRepository.saveAll(milestones);
        }

        List<Reminder> shiftedReminders = List.of();
        if (shiftDays > 0) {
            List<Reminder> scheduled = reminderRepository
                    .findByProjectIdAndStatusOrderByScheduledAtAsc(projectId, ReminderStatus.SCHEDULED);
            for (Reminder reminder : scheduled) {
                reminder.setScheduledAt(reminder.getScheduledAt().plusDays(shiftDays));
            }
            shiftedReminders = reminderRepository.saveAll(scheduled);
        }
        return new RescheduleResult(updatedDeadline, reminderMapper.toResponses(shiftedReminders));
    }

    private LocalDate parseIsoDate(String value) {
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException exception) {
            return null;
        }
    }

    private String addCostToPriceValue(String currentValue, BigDecimal extraCost) {
        BigDecimal parsed = parseCurrencyAmount(currentValue);
        if (parsed != null) {
            BigDecimal updated = parsed.add(extraCost);
            return formatRupiah(updated);
        }
        return currentValue + " (+" + formatRupiah(extraCost) + ")";
    }

    static BigDecimal parseCurrencyAmount(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.regionMatches(true, 0, "Rp", 0, 2)) {
            trimmed = trimmed.substring(2).trim();
        } else if (trimmed.regionMatches(true, 0, "IDR", 0, 3)) {
            trimmed = trimmed.substring(3).trim();
        }
        if (!trimmed.matches("[0-9][0-9.,]*")) {
            return null;
        }
        // Handle US/ISO decimals ("1000000.00", "10,000,000.50") vs Indonesian dot-grouped ("10.000.000", "10.000.000,50").
        String normalized;
        if (trimmed.matches("\\d+(\\.\\d{1,2})?")) {
            normalized = trimmed;
        } else if (trimmed.matches("\\d{1,3}(,\\d{3})+(\\.\\d{1,2})?")) {
            normalized = trimmed.replace(",", "");
        } else if (trimmed.matches("\\d{1,3}(\\.\\d{3})+(,\\d{1,2})?")) {
            normalized = trimmed.replace(".", "").replace(",", ".");
        } else {
            return null;
        }
        try {
            return new BigDecimal(normalized);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private String formatRupiah(BigDecimal amount) {
        NumberFormat format = NumberFormat.getNumberInstance(Locale.US);
        boolean hasFraction = amount.stripTrailingZeros().scale() > 0;
        format.setMinimumFractionDigits(hasFraction ? 2 : 0);
        format.setMaximumFractionDigits(hasFraction ? 2 : 0);
        return "Rp" + format.format(amount);
    }

    public record RescheduleResult(LocalDate updatedDeadline, List<ReminderResponse> rescheduledReminders) {
    }
}
