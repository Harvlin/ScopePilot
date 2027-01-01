package com.scopepilot.backend.services.impl;

import com.scopepilot.backend.domain.entities.Project;
import com.scopepilot.backend.domain.entities.RateCardItem;
import com.scopepilot.backend.domain.entities.AgreementItem;
import com.scopepilot.backend.domain.enums.AgreementItemType;
import com.scopepilot.backend.domain.enums.ConfirmationStatus;
import com.scopepilot.backend.repositories.AgreementItemRepository;
import com.scopepilot.backend.repositories.ProjectRepository;
import com.scopepilot.backend.repositories.RateCardItemRepository;
import com.scopepilot.backend.exceptions.ResourceNotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

@Component
public class ImpactCalculator {

    private static final List<DefaultCatalogItem> DEFAULT_CATALOG = List.of(
            new DefaultCatalogItem("minor ui revision", new BigDecimal("2.00")),
            new DefaultCatalogItem("add 1 landing page section", new BigDecimal("4.00")),
            new DefaultCatalogItem("simple admin dashboard module", new BigDecimal("12.00")));

    // Maps standard work labels onto project rate card categories, which may be in Indonesian.
    private static final List<CategoryAlias> CATEGORY_ALIASES = List.of(
            new CategoryAlias(
                    Set.of("minor ui revision", "revision", "revisi"),
                    Set.of("revision", "revisi")),
            new CategoryAlias(
                    Set.of("add 1 landing page section", "landing page section", "section",
                            "gallery", "galeri", "gallery section", "section galeri"),
                    Set.of("section", "landing page")),
            new CategoryAlias(
                    Set.of("simple admin dashboard module", "admin dashboard", "dashboard admin"),
                    Set.of("dashboard")),
            new CategoryAlias(
                    Set.of("extra 30s vertical cutdown", "vertical cutdown"),
                    Set.of("editing")),
            new CategoryAlias(
                    Set.of("additional packaging mockup", "packaging mockup"),
                    Set.of("asset", "aset")));

    private final ProjectRepository projectRepository;
    private final RateCardItemRepository rateCardItemRepository;
    private final AgreementItemRepository agreementItemRepository;
    private final BigDecimal workHoursPerDay;

    public ImpactCalculator(
            ProjectRepository projectRepository,
            RateCardItemRepository rateCardItemRepository,
            AgreementItemRepository agreementItemRepository,
            @Value("${scopepilot.agent.work-hours-per-day:6}") BigDecimal workHoursPerDay) {
        if (workHoursPerDay.signum() <= 0) {
            throw new IllegalArgumentException("scopepilot.agent.work-hours-per-day must be positive");
        }
        this.projectRepository = projectRepository;
        this.rateCardItemRepository = rateCardItemRepository;
        this.agreementItemRepository = agreementItemRepository;
        this.workHoursPerDay = workHoursPerDay;
    }

    @Transactional(readOnly = true)
    public CalculationResult estimate(Long projectId, List<String> requestedItems) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));
        List<RateCardItem> catalog = rateCardItemRepository.findByProjectIdOrderByIdAsc(projectId);
        List<ItemImpact> impacts = new java.util.ArrayList<>();
        BigDecimal totalHours = BigDecimal.ZERO.setScale(2);
        BigDecimal totalCost = BigDecimal.ZERO.setScale(2);
        for (String requestedItem : requestedItems) {
            Optional<BigDecimal> hours = findHours(catalog, requestedItem);
            if (hours.isEmpty()) {
                return new CalculationResult(
                        List.copyOf(impacts),
                        totalHours,
                        totalCost,
                        0,
                        null,
                        true,
                        "No standard-hour catalog item matches: " + requestedItem);
            }
            BigDecimal cost = hours.get().multiply(project.getHourlyRate()).setScale(2, RoundingMode.HALF_UP);
            impacts.add(new ItemImpact(requestedItem, hours.get(), cost));
            totalHours = totalHours.add(hours.get()).setScale(2, RoundingMode.HALF_UP);
            totalCost = totalCost.add(cost).setScale(2, RoundingMode.HALF_UP);
        }
        int deadlineShiftDays = totalHours.divide(workHoursPerDay, 0, RoundingMode.CEILING).intValueExact();
        LocalDate shiftedDeadline = null;
        if (deadlineShiftDays > 0) {
            Optional<LocalDate> currentDeadline = findConfirmedDeadline(projectId);
            if (currentDeadline.isEmpty()) {
                return new CalculationResult(
                        List.copyOf(impacts),
                        totalHours,
                        totalCost,
                        deadlineShiftDays,
                        null,
                        true,
                        "A confirmed deadline is required to calculate the shifted deadline");
            }
            shiftedDeadline = shiftDeadline(currentDeadline.get(), deadlineShiftDays);
        }
        return new CalculationResult(
                List.copyOf(impacts),
                totalHours,
                totalCost,
                deadlineShiftDays,
                shiftedDeadline,
                false,
                null);
    }

    public long overdueDays(LocalDate dueDate, LocalDate currentDate) {
        return currentDate.isAfter(dueDate) ? ChronoUnit.DAYS.between(dueDate, currentDate) : 0;
    }

    public LocalDate shiftDeadline(LocalDate deadline, int shiftDays) {
        return deadline.plusDays(shiftDays);
    }

    private Optional<BigDecimal> findHours(List<RateCardItem> catalog, String requestedItem) {
        String normalized = normalize(requestedItem);
        Optional<BigDecimal> byDescription = catalog.stream()
                .filter(item -> normalize(item.getDescription()).equals(normalized))
                .map(RateCardItem::getStandardHours)
                .findFirst();
        if (byDescription.isPresent()) {
            return byDescription;
        }
        Optional<BigDecimal> byCategory = catalog.stream()
                .filter(item -> normalize(item.getCategory()).equals(normalized))
                .map(RateCardItem::getStandardHours)
                .findFirst();
        if (byCategory.isPresent()) {
            return byCategory;
        }
        Optional<BigDecimal> byAlias = CATEGORY_ALIASES.stream()
                .filter(alias -> alias.labels().contains(normalized))
                .flatMap(alias -> catalog.stream()
                        .filter(item -> alias.categories().contains(normalize(item.getCategory()))))
                .map(RateCardItem::getStandardHours)
                .findFirst();
        if (byAlias.isPresent()) {
            return byAlias;
        }
        return DEFAULT_CATALOG.stream()
                .filter(item -> item.description().equals(normalized))
                .map(DefaultCatalogItem::hours)
                .findFirst();
    }

    private Optional<LocalDate> findConfirmedDeadline(Long projectId) {
        return agreementItemRepository.findByProjectIdOrderByIdAsc(projectId).stream()
                .filter(item -> item.getType() == AgreementItemType.DEADLINE
                        && item.getConfirmationStatus() == ConfirmationStatus.CONFIRMED)
                .map(AgreementItem::getValue)
                .map(this::parseDate)
                .filter(Optional::isPresent)
                .map(Optional::get)
                .findFirst();
    }

    private Optional<LocalDate> parseDate(String value) {
        try {
            return Optional.of(LocalDate.parse(value.trim()));
        } catch (DateTimeParseException exception) {
            return Optional.empty();
        }
    }

    private String normalize(String value) {
        return value.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    public record ItemImpact(String item, BigDecimal hours, BigDecimal cost) {
    }

    public record CalculationResult(
            List<ItemImpact> items,
            BigDecimal totalHours,
            BigDecimal totalCost,
            int deadlineShiftDays,
            LocalDate shiftedDeadline,
            boolean requiresUserInput,
            String question
    ) {}

    private record DefaultCatalogItem(String description, BigDecimal hours) {
    }

    private record CategoryAlias(Set<String> labels, Set<String> categories) {
    }
}
