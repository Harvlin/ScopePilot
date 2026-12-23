package com.scopepilot.backend;

import com.scopepilot.backend.domain.entities.AgreementItem;
import com.scopepilot.backend.domain.entities.Project;
import com.scopepilot.backend.domain.entities.RateCardItem;
import com.scopepilot.backend.domain.enums.AgreementItemType;
import com.scopepilot.backend.domain.enums.ConfirmationStatus;
import com.scopepilot.backend.repositories.AgreementItemRepository;
import com.scopepilot.backend.repositories.ProjectRepository;
import com.scopepilot.backend.repositories.RateCardItemRepository;
import com.scopepilot.backend.services.impl.ImpactCalculator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ImpactCalculatorTest {

    @Test
    void computesHoursCostAndShiftFromCatalogAndConfirmedDeadline() {
        ProjectRepository projects = mock(ProjectRepository.class);
        RateCardItemRepository catalog = mock(RateCardItemRepository.class);
        AgreementItemRepository agreements = mock(AgreementItemRepository.class);
        Project project = Project.builder().id(7L).hourlyRate(new BigDecimal("100000.00")).build();
        RateCardItem item = RateCardItem.builder()
                .description("Minor UI revision")
                .category("Revision")
                .standardHours(new BigDecimal("2.00"))
                .build();
        AgreementItem deadline = AgreementItem.builder()
                .type(AgreementItemType.DEADLINE)
                .value("2027-01-15")
                .confirmationStatus(ConfirmationStatus.CONFIRMED)
                .build();
        when(projects.findById(7L)).thenReturn(Optional.of(project));
        when(catalog.findByProjectIdOrderByIdAsc(7L)).thenReturn(List.of(item));
        when(agreements.findByProjectIdOrderByIdAsc(7L)).thenReturn(List.of(deadline));

        var result = new ImpactCalculator(projects, catalog, agreements, new BigDecimal("6"))
                .estimate(7L, List.of("Minor UI revision"));

        assertThat(result.totalHours()).isEqualByComparingTo("2.00");
        assertThat(result.totalCost()).isEqualByComparingTo("200000.00");
        assertThat(result.deadlineShiftDays()).isEqualTo(1);
        assertThat(result.shiftedDeadline()).isEqualTo(LocalDate.of(2027, 1, 16));
        assertThat(result.requiresUserInput()).isFalse();
    }

    @Test
    void requestsClarificationInsteadOfGuessingUnknownCatalogItem() {
        ProjectRepository projects = mock(ProjectRepository.class);
        RateCardItemRepository catalog = mock(RateCardItemRepository.class);
        AgreementItemRepository agreements = mock(AgreementItemRepository.class);
        when(projects.findById(7L)).thenReturn(Optional.of(
                Project.builder().id(7L).hourlyRate(new BigDecimal("100000")).build()));
        when(catalog.findByProjectIdOrderByIdAsc(7L)).thenReturn(List.of());

        var result = new ImpactCalculator(projects, catalog, agreements, new BigDecimal("6"))
                .estimate(7L, List.of("Uncatalogued custom workflow"));

        assertThat(result.requiresUserInput()).isTrue();
        assertThat(result.question()).contains("No standard-hour catalog item");
    }

    @Test
    void exactDescriptionMatchesBeforeEarlierCategoryMatch() {
        ProjectRepository projects = mock(ProjectRepository.class);
        RateCardItemRepository catalog = mock(RateCardItemRepository.class);
        AgreementItemRepository agreements = mock(AgreementItemRepository.class);
        when(projects.findById(7L)).thenReturn(Optional.of(
                Project.builder().id(7L).hourlyRate(new BigDecimal("100000")).build()));
        when(catalog.findByProjectIdOrderByIdAsc(7L)).thenReturn(List.of(
                RateCardItem.builder().category("Landing page").description("Hero tweak").standardHours(new BigDecimal("1.00")).build(),
                RateCardItem.builder().category("Feature").description("Landing page").standardHours(new BigDecimal("5.00")).build()));
        when(agreements.findByProjectIdOrderByIdAsc(7L)).thenReturn(List.of(
                AgreementItem.builder().type(AgreementItemType.DEADLINE).value("2027-01-15")
                        .confirmationStatus(ConfirmationStatus.CONFIRMED).build()));

        var result = new ImpactCalculator(projects, catalog, agreements, new BigDecimal("6"))
                .estimate(7L, List.of("Landing page"));

        assertThat(result.totalHours()).isEqualByComparingTo("5.00");
        assertThat(result.totalCost()).isEqualByComparingTo("500000.00");
    }

    @Test
    void computesMultiItemSumOverdueDaysAndDeadlineShiftDeterministically() {
        ProjectRepository projects = mock(ProjectRepository.class);
        RateCardItemRepository catalog = mock(RateCardItemRepository.class);
        AgreementItemRepository agreements = mock(AgreementItemRepository.class);
        when(projects.findById(7L)).thenReturn(Optional.of(
                Project.builder().id(7L).hourlyRate(new BigDecimal("100000.00")).build()));
        when(catalog.findByProjectIdOrderByIdAsc(7L)).thenReturn(List.of());
        when(agreements.findByProjectIdOrderByIdAsc(7L)).thenReturn(List.of(
                AgreementItem.builder().type(AgreementItemType.DEADLINE).value("2027-01-15")
                        .confirmationStatus(ConfirmationStatus.CONFIRMED).build()));

        var calculator = new ImpactCalculator(projects, catalog, agreements, new BigDecimal("6"));
        var result = calculator.estimate(7L, List.of(
                "Minor UI revision",
                "Simple admin dashboard module"));

        // 2h + 12h = 14h -> Rp1,400,000 -> ceil(14/6) = +3 days (2027-01-18)
        assertThat(result.totalHours()).isEqualByComparingTo("14.00");
        assertThat(result.totalCost()).isEqualByComparingTo("1400000.00");
        assertThat(result.deadlineShiftDays()).isEqualTo(3);
        assertThat(result.shiftedDeadline()).isEqualTo(LocalDate.of(2027, 1, 18));
        assertThat(calculator.overdueDays(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 22))).isEqualTo(2);
        assertThat(calculator.overdueDays(LocalDate.of(2026, 12, 22), LocalDate.of(2026, 12, 22))).isEqualTo(0);
    }
}
