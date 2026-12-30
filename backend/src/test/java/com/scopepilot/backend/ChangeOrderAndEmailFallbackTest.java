package com.scopepilot.backend;

import com.scopepilot.backend.domain.dto.ActionExecuteRequest;
import com.scopepilot.backend.domain.dto.AgentRunStartRequest;
import com.scopepilot.backend.domain.entities.Action;
import com.scopepilot.backend.domain.entities.AgreementItem;
import com.scopepilot.backend.domain.entities.Finding;
import com.scopepilot.backend.domain.entities.Project;
import com.scopepilot.backend.domain.entities.Reminder;
import com.scopepilot.backend.domain.entities.TraceStep;
import com.scopepilot.backend.domain.enums.ActionStatus;
import com.scopepilot.backend.domain.enums.ActionTier;
import com.scopepilot.backend.domain.enums.ActionType;
import com.scopepilot.backend.domain.enums.AgreementItemType;
import com.scopepilot.backend.domain.enums.ConfirmationStatus;
import com.scopepilot.backend.domain.enums.FindingStatus;
import com.scopepilot.backend.domain.enums.FindingType;
import com.scopepilot.backend.domain.enums.ReminderStatus;
import com.scopepilot.backend.domain.enums.ReminderType;
import com.scopepilot.backend.mappers.ActionMapperImpl;
import com.scopepilot.backend.mappers.ReminderMapperImpl;
import com.scopepilot.backend.repositories.ActionRepository;
import com.scopepilot.backend.repositories.AgreementItemRepository;
import com.scopepilot.backend.repositories.FindingRepository;
import com.scopepilot.backend.repositories.MessageRepository;
import com.scopepilot.backend.repositories.PaymentMilestoneRepository;
import com.scopepilot.backend.repositories.ProjectRepository;
import com.scopepilot.backend.repositories.RateCardItemRepository;
import com.scopepilot.backend.repositories.ReminderRepository;
import com.scopepilot.backend.repositories.TraceStepRepository;
import com.scopepilot.backend.services.ProjectIngestionService;
import com.scopepilot.backend.services.impl.ActionServiceImpl;
import com.scopepilot.backend.services.impl.AgentToolRegistry;
import com.scopepilot.backend.services.impl.ApprovalTokenServiceImpl;
import com.scopepilot.backend.services.impl.ChangeOrderPdfGenerator;
import com.scopepilot.backend.services.impl.DeadlineRescheduler;
import com.scopepilot.backend.services.impl.ImpactCalculator;
import com.scopepilot.backend.services.impl.PayloadHashCalculator;
import com.scopepilot.backend.services.impl.T2ApprovalTokenGate;
import com.scopepilot.backend.services.impl.AgentToolSet;
import com.scopepilot.backend.services.impl.RunEventPublisher;
import com.scopepilot.backend.services.impl.SandboxEmailSender;
import com.scopepilot.backend.services.impl.StrategyDraftComposer;
import com.scopepilot.backend.validators.DraftMessageGuardrail;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ChangeOrderAndEmailFallbackTest {

    @Test
    void emailRetriesOnceThenFallsBackToWaMeAndLogsTraceStep() {
        SandboxEmailSender sender = new SandboxEmailSender(true, 0);
        var recovered = sender.sendWithSingleRetry("client@tokokopi.id", "628123", "Subj", "Hello client", 1);
        assertThat(recovered.sent()).isTrue();
        assertThat(recovered.attempts()).isEqualTo(2);

        Project project = Project.builder().id(1L).name("Coffee Shop").clientName("Toko Kopi")
                .hourlyRate(new BigDecimal("100000")).build();
        Finding finding = Finding.builder().id(9L).project(project).type(FindingType.OUT_OF_SCOPE)
                .estimatedHours(new BigDecimal("4.00")).estimatedCost(new BigDecimal("400000.00"))
                .deadlineShiftDays(1).status(FindingStatus.OPEN).build();
        String draft = "Hi Toko Kopi, please review this scope update.";
        Action emailAction = Action.builder()
                .id(77L)
                .finding(finding)
                .type(ActionType.SEND_EMAIL)
                .tier(ActionTier.T2)
                .status(ActionStatus.DRAFT)
                .draftContent(draft)
                .payloadHash(PayloadHashCalculator.sha256(draft))
                .build();

        ActionRepository actionRepo = mock(ActionRepository.class);
        TraceStepRepository traceRepo = mock(TraceStepRepository.class);
        when(actionRepo.findWithProjectById(77L)).thenReturn(Optional.of(emailAction));
        when(actionRepo.findWithLockById(77L)).thenReturn(Optional.of(emailAction));
        when(actionRepo.saveAndFlush(any(Action.class))).thenAnswer(inv -> inv.getArgument(0));
        when(actionRepo.save(any(Action.class))).thenAnswer(inv -> inv.getArgument(0));
        when(traceRepo.findByRunIdOrderBySequenceNoAsc(any(UUID.class))).thenReturn(List.of());
        when(traceRepo.save(any(TraceStep.class))).thenAnswer(inv -> {
            TraceStep step = inv.getArgument(0);
            step.setId(1L);
            return step;
        });

        ApprovalTokenServiceImpl tokenService = new ApprovalTokenServiceImpl(actionRepo);
        Action approved = tokenService.approveAndMint(77L);
        String token = approved.getApprovalTokenId();

        var toolSet = new AgentToolSet(
                mock(ProjectRepository.class),
                mock(AgreementItemRepository.class),
                mock(PaymentMilestoneRepository.class),
                mock(MessageRepository.class),
                mock(RateCardItemRepository.class),
                mock(ReminderRepository.class),
                actionRepo,
                mock(ProjectIngestionService.class),
                mock(ImpactCalculator.class),
                new ChangeOrderPdfGenerator(),
                sender,
                mock(DeadlineRescheduler.class));
        var registry = new AgentToolRegistry(toolSet, new T2ApprovalTokenGate(tokenService));

        TransactionTemplate txTemplate = mock(TransactionTemplate.class);
        when(txTemplate.execute(any())).thenAnswer(inv -> {
            TransactionCallback<?> cb = inv.getArgument(0);
            return cb.doInTransaction(mock(TransactionStatus.class));
        });

        var actionService = new ActionServiceImpl(
                mock(ProjectRepository.class),
                mock(FindingRepository.class),
                actionRepo,
                traceRepo,
                new ActionMapperImpl(),
                tokenService,
                new StrategyDraftComposer(),
                new DraftMessageGuardrail(),
                new ChangeOrderPdfGenerator(),
                registry,
                new RunEventPublisher(),
                txTemplate);

        var response = actionService.executeAction(77L, new ActionExecuteRequest(
                token, approved.getPayloadHash(), "client@tokokopi.id", "628123456", 2, null));

        assertThat(response.executed()).isFalse();
        assertThat(response.action().status()).isEqualTo(ActionStatus.FAILED);
        assertThat(response.attempts()).isEqualTo(2);
        assertThat(response.fallbackChannel()).isEqualTo("WHATSAPP_WA_ME");
        assertThat(response.waMeUrl()).startsWith("https://wa.me/628123456?text=");
        assertThat(emailAction.getApprovalTokenId()).isNull();
    }

    @Test
    void pdfGeneratorProducesValidPdfAndReschedulerShiftsDeadlineAndReminders() {
        Project project = Project.builder().id(1L).name("Coffee Shop").clientName("Toko Kopi")
                .hourlyRate(new BigDecimal("100000.00")).build();
        Finding finding = Finding.builder().id(11L).project(project).type(FindingType.OUT_OF_SCOPE)
                .estimatedHours(new BigDecimal("14.00")).estimatedCost(new BigDecimal("1400000.00"))
                .deadlineShiftDays(5).status(FindingStatus.OPEN).build();
        Action action = Action.builder().id(88L).finding(finding).type(ActionType.FINALIZE_CHANGE_ORDER)
                .tier(ActionTier.T2).status(ActionStatus.EXECUTED)
                .draftContent("Add simple admin dashboard module").build();

        byte[] pdfBytes = new ChangeOrderPdfGenerator().generate(action, true);
        assertThat(new String(pdfBytes, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");

        AgreementItemRepository agreementRepo = mock(AgreementItemRepository.class);
        ReminderRepository reminderRepo = mock(ReminderRepository.class);
        AgreementItem deadline = AgreementItem.builder().id(1L).project(project)
                .type(AgreementItemType.DEADLINE).value("2027-01-15")
                .confirmationStatus(ConfirmationStatus.CONFIRMED).build();
        AgreementItem price = AgreementItem.builder().id(2L).project(project)
                .type(AgreementItemType.PRICE).value("Rp10,000,000")
                .confirmationStatus(ConfirmationStatus.CONFIRMED).build();
        Reminder reminder = Reminder.builder().id(3L).project(project).type(ReminderType.DEADLINE)
                .scheduledAt(LocalDateTime.of(2027, 1, 14, 9, 0)).status(ReminderStatus.SCHEDULED).build();

        when(agreementRepo.findByProjectIdOrderByIdAsc(1L)).thenReturn(List.of(deadline, price));
        when(reminderRepo.findByProjectIdAndStatusOrderByScheduledAtAsc(1L, ReminderStatus.SCHEDULED))
                .thenReturn(List.of(reminder));
        when(reminderRepo.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));

        var rescheduler = new DeadlineRescheduler(
                agreementRepo,
                reminderRepo,
                new ImpactCalculator(mock(ProjectRepository.class), mock(RateCardItemRepository.class),
                        agreementRepo, new BigDecimal("6")),
                new ReminderMapperImpl());

        var result = rescheduler.applyChangeOrder(finding);
        assertThat(result.updatedDeadline()).isEqualTo(LocalDate.of(2027, 1, 20));
        assertThat(deadline.getValue()).isEqualTo("2027-01-20");
        assertThat(price.getValue()).isEqualTo("Rp11,400,000");
        assertThat(result.rescheduledReminders()).hasSize(1);
        assertThat(result.rescheduledReminders().getFirst().scheduledAt())
                .isEqualTo(LocalDateTime.of(2027, 1, 19, 9, 0));
    }
}
