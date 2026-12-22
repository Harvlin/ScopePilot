package com.scopepilot.backend.services.impl;

import com.scopepilot.backend.domain.dto.ReminderResponse;
import com.scopepilot.backend.domain.entities.AgreementItem;
import com.scopepilot.backend.domain.entities.Finding;
import com.scopepilot.backend.domain.entities.Reminder;
import com.scopepilot.backend.domain.enums.AgreementItemType;
import com.scopepilot.backend.domain.enums.ConfirmationStatus;
import com.scopepilot.backend.domain.enums.ReminderStatus;
import com.scopepilot.backend.mappers.ReminderMapper;
import com.scopepilot.backend.repositories.AgreementItemRepository;
import com.scopepilot.backend.repositories.ReminderRepository;
import lombok.RequiredArgsConstructor;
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
@RequiredArgsConstructor
public class DeadlineRescheduler {

    private final AgreementItemRepository agreementItemRepository;
    private final ReminderRepository reminderRepository;
    private final ImpactCalculator impactCalculator;
    private final ReminderMapper reminderMapper;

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
        String digits = currentValue.replaceAll("[^0-9]", "");
        if (!digits.isEmpty()) {
            try {
                BigDecimal updated = new BigDecimal(digits).add(extraCost);
                NumberFormat format = NumberFormat.getNumberInstance(Locale.US);
                format.setMaximumFractionDigits(0);
                return "Rp" + format.format(updated);
            } catch (NumberFormatException ignored) {
            }
        }
        NumberFormat format = NumberFormat.getNumberInstance(Locale.US);
        format.setMaximumFractionDigits(0);
        return currentValue + " (+Rp" + format.format(extraCost) + ")";
    }

    public record RescheduleResult(LocalDate updatedDeadline, List<ReminderResponse> rescheduledReminders) {
    }
}
