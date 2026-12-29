package com.scopepilot.backend;

import com.scopepilot.backend.domain.entities.AgreementItem;
import com.scopepilot.backend.domain.entities.Finding;
import com.scopepilot.backend.domain.entities.Message;
import com.scopepilot.backend.domain.entities.PaymentMilestone;
import com.scopepilot.backend.domain.entities.Project;
import com.scopepilot.backend.domain.entities.RateCardItem;
import com.scopepilot.backend.domain.enums.AgreementItemType;
import com.scopepilot.backend.domain.enums.ConfirmationStatus;
import com.scopepilot.backend.domain.enums.FindingStatus;
import com.scopepilot.backend.domain.enums.FindingType;
import com.scopepilot.backend.domain.enums.MessageSender;
import com.scopepilot.backend.domain.enums.PaymentStatus;
import com.scopepilot.backend.repositories.AgreementItemRepository;
import com.scopepilot.backend.repositories.FindingRepository;
import com.scopepilot.backend.repositories.MessageRepository;
import com.scopepilot.backend.repositories.PaymentMilestoneRepository;
import com.scopepilot.backend.repositories.ProjectRepository;
import com.scopepilot.backend.repositories.RateCardItemRepository;
import com.scopepilot.backend.repositories.ReminderRepository;
import com.scopepilot.backend.services.impl.DeadlineRescheduler;
import com.scopepilot.backend.services.impl.DeterministicChatTriager;
import com.scopepilot.backend.services.impl.HistoryInvestigationService;
import com.scopepilot.backend.services.impl.ImpactCalculator;
import com.scopepilot.backend.mappers.ReminderMapperImpl;
import com.scopepilot.backend.validators.FindingEvidenceValidator;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class HistoryInvestigationAndTriageTest {

    @Test
    void deadlineReschedulerParsesDecimalStringsWithoutHundredFoldInflation() {
        Project project = Project.builder().id(1L).name("Site").clientName("Kopi").build();
        Finding finding = Finding.builder().id(2L).project(project)
                .estimatedCost(new BigDecimal("500000.00")).deadlineShiftDays(0).build();
        AgreementItem decimalPrice = AgreementItem.builder()
                .id(1L).project(project).type(AgreementItemType.PRICE).value("1000000.00")
                .confirmationStatus(ConfirmationStatus.CONFIRMED).build();

        AgreementItemRepository agreementRepo = mock(AgreementItemRepository.class);
        when(agreementRepo.findByProjectIdOrderByIdAsc(1L)).thenReturn(List.of(decimalPrice));

        var rescheduler = new DeadlineRescheduler(
                agreementRepo,
                mock(ReminderRepository.class),
                new ImpactCalculator(mock(ProjectRepository.class), mock(RateCardItemRepository.class),
                        agreementRepo, new BigDecimal("6")),
                new ReminderMapperImpl());

        rescheduler.applyChangeOrder(finding);
        assertThat(decimalPrice.getValue()).isEqualTo("Rp1,500,000");
    }

    @Test
    void triagerDetectsIndonesianAmbiguityLexiconAndMissingBriefReferences() {
        DeterministicChatTriager triager = new DeterministicChatTriager();
        List<Message> messages = List.of(
                Message.builder().id(1L).sentAt(LocalDateTime.of(2026, 12, 10, 9, 0))
                        .sender(MessageSender.CLIENT).content("Revisi tipis dong, ganti dikit warnanya").build(),
                Message.builder().id(2L).sentAt(LocalDateTime.of(2026, 12, 11, 10, 0))
                        .sender(MessageSender.CLIENT).content("Sekalian tambahin dong fitur katalog").build(),
                Message.builder().id(3L).sentAt(LocalDateTime.of(2026, 12, 12, 11, 0))
                        .sender(MessageSender.FREELANCER).content("Oke bisa, gas nanti saya kerjain").build(),
                Message.builder().id(4L).sentAt(LocalDateTime.of(2026, 12, 13, 12, 0))
                        .sender(MessageSender.CLIENT).content("Tolong kerjain sesuai brief kemarin ya").build()
        );

        var withoutDoc = triager.triage(messages, false);
        assertThat(withoutDoc.candidates()).hasSize(4);
        assertThat(withoutDoc.runningRevisionCount()).isEqualTo(1);
        assertThat(withoutDoc.unUploadedDocumentReferences()).hasSize(1);
        assertThat(withoutDoc.candidates().getFirst().matchedSignals())
                .contains("revisi tipis", "ganti dikit");
        assertThat(withoutDoc.candidates().get(2).suggestedCategory())
                .isEqualTo("IMPLICIT_COMMITMENT");
    }

    @Test
    void investigatesHistoryWideRevisionsRecordsFirstCrossingAndComputesHiddenBill() {
        Project project = Project.builder().id(1L).name("Coffee Shop").clientName("Toko Kopi")
                .hourlyRate(new BigDecimal("100000.00")).build();
        List<AgreementItem> items = List.of(
                AgreementItem.builder().id(1L).project(project).type(AgreementItemType.DELIVERABLE)
                        .value("Coffee Shop Landing Page (5 sections)").confirmationStatus(ConfirmationStatus.CONFIRMED).build(),
                AgreementItem.builder().id(2L).project(project).type(AgreementItemType.REVISION_LIMIT)
                        .value("2").confirmationStatus(ConfirmationStatus.CONFIRMED).revisionsUsed(0).build(),
                AgreementItem.builder().id(3L).project(project).type(AgreementItemType.DEADLINE)
                        .value("2027-01-15").confirmationStatus(ConfirmationStatus.CONFIRMED).build());
        List<PaymentMilestone> milestones = List.of(
                PaymentMilestone.builder().id(10L).project(project).milestoneName("Termin 2")
                        .amount(new BigDecimal("5000000.00")).dueDate(LocalDate.of(2026, 12, 20))
                        .status(PaymentStatus.UNPAID).build());
        List<Message> messages = List.of(
                Message.builder().id(101L).project(project).sentAt(LocalDateTime.of(2026, 12, 10, 9, 0))
                        .sender(MessageSender.CLIENT).content("Sepakat 2 rounds of revisions ya.").build(),
                Message.builder().id(102L).project(project).sentAt(LocalDateTime.of(2026, 12, 12, 9, 0))
                        .sender(MessageSender.CLIENT).content("Revisi 1: ganti tombol").build(),
                Message.builder().id(103L).project(project).sentAt(LocalDateTime.of(2026, 12, 14, 9, 0))
                        .sender(MessageSender.CLIENT).content("Revisi 2: ubah foto").build(),
                Message.builder().id(104L).project(project).sentAt(LocalDateTime.of(2026, 12, 18, 9, 0))
                        .sender(MessageSender.CLIENT).content("Revisi 3: revisi tipis font header").build(),
                Message.builder().id(105L).project(project).sentAt(LocalDateTime.of(2026, 12, 21, 9, 0))
                        .sender(MessageSender.CLIENT).content("Tambah simple admin dashboard ya").build(),
                Message.builder().id(106L).project(project).sentAt(LocalDateTime.of(2026, 12, 21, 9, 5))
                        .sender(MessageSender.FREELANCER).content("Oke bisa sekalian nanti saya tambahin.").build());

        ProjectRepository projectRepo = mock(ProjectRepository.class);
        AgreementItemRepository agreementRepo = mock(AgreementItemRepository.class);
        PaymentMilestoneRepository milestoneRepo = mock(PaymentMilestoneRepository.class);
        MessageRepository messageRepo = mock(MessageRepository.class);
        RateCardItemRepository rateCardRepo = mock(RateCardItemRepository.class);
        FindingRepository findingRepo = mock(FindingRepository.class);

        when(projectRepo.findById(1L)).thenReturn(Optional.of(project));
        when(projectRepo.existsById(1L)).thenReturn(true);
        when(agreementRepo.findByProjectIdOrderByIdAsc(1L)).thenReturn(items);
        when(milestoneRepo.findByProjectIdOrderByIdAsc(1L)).thenReturn(milestones);
        when(messageRepo.findByProjectIdOrderBySentAtAsc(1L)).thenReturn(messages);
        when(rateCardRepo.findByProjectIdOrderByIdAsc(1L)).thenReturn(List.of(
                RateCardItem.builder().category("Revision").description("Minor UI revision")
                        .standardHours(new BigDecimal("2.00")).build(),
                RateCardItem.builder().category("Dashboard").description("Simple admin dashboard module")
                        .standardHours(new BigDecimal("12.00")).build()));
        when(findingRepo.findByProjectIdOrderByIdAsc(1L)).thenReturn(List.of());
        AtomicLong findingIds = new AtomicLong(1);
        when(findingRepo.save(any(Finding.class))).thenAnswer(inv -> {
            Finding f = inv.getArgument(0);
            f.setId(findingIds.getAndIncrement());
            return f;
        });

        var service = new HistoryInvestigationService(
                projectRepo, agreementRepo, milestoneRepo, messageRepo, findingRepo,
                new DeterministicChatTriager(),
                new ImpactCalculator(projectRepo, rateCardRepo, agreementRepo, new BigDecimal("6")),
                new FindingEvidenceValidator(),
                new ObjectMapper());

        var outcome = service.investigateHistory(1L, List.of("Minor UI revision"), LocalDate.of(2026, 12, 22));
        assertThat(outcome.runningRevisionCount()).isEqualTo(3);
        assertThat(outcome.createdFindings()).hasSize(4);

        Finding revisionFinding = outcome.createdFindings().stream()
                .filter(f -> f.getType() == FindingType.REVISION_OVERAGE)
                .findFirst().orElseThrow();
        assertThat(revisionFinding.getFirstCrossingMessageId()).isEqualTo(104L);
        assertThat(revisionFinding.getEvidenceMessageIds()).isEqualTo("[102,103,104]");

        when(findingRepo.findByProjectIdOrderByIdAsc(1L)).thenReturn(outcome.createdFindings());
        var hiddenBill = service.computeHiddenBill(1L);
        assertThat(hiddenBill.totalUnbilledHours()).isEqualByComparingTo("14.00");
        assertThat(hiddenBill.totalExtraCost()).isEqualByComparingTo("1400000.00");
        assertThat(hiddenBill.maxDeadlineShiftDays()).isEqualTo(2);
        assertThat(hiddenBill.disclaimer()).isEqualTo("Estimate only, not legal advice.");
    }
}
