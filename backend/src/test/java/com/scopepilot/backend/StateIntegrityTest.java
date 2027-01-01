package com.scopepilot.backend;

import com.scopepilot.backend.config.AgentExecutionConfig.AgentExecutionProperties;
import com.scopepilot.backend.domain.dto.ActionExecuteRequest;
import com.scopepilot.backend.domain.dto.AgentRunResumeRequest;
import com.scopepilot.backend.domain.dto.AgentRunStartRequest;
import com.scopepilot.backend.domain.entities.Action;
import com.scopepilot.backend.domain.entities.AgentRun;
import com.scopepilot.backend.domain.entities.AgreementItem;
import com.scopepilot.backend.domain.entities.Finding;
import com.scopepilot.backend.domain.entities.Message;
import com.scopepilot.backend.domain.entities.PaymentMilestone;
import com.scopepilot.backend.domain.entities.Project;
import com.scopepilot.backend.domain.entities.RateCardItem;
import com.scopepilot.backend.domain.entities.Reminder;
import com.scopepilot.backend.domain.entities.TraceStep;
import com.scopepilot.backend.domain.enums.ActionStatus;
import com.scopepilot.backend.domain.enums.ActionTier;
import com.scopepilot.backend.domain.enums.ActionType;
import com.scopepilot.backend.domain.enums.AgentRunStatus;
import com.scopepilot.backend.domain.enums.AgreementItemType;
import com.scopepilot.backend.domain.enums.ConfirmationStatus;
import com.scopepilot.backend.domain.enums.FindingStatus;
import com.scopepilot.backend.domain.enums.FindingType;
import com.scopepilot.backend.domain.enums.MessageSender;
import com.scopepilot.backend.domain.enums.PaymentStatus;
import com.scopepilot.backend.domain.enums.ProjectStatus;
import com.scopepilot.backend.domain.enums.ReminderStatus;
import com.scopepilot.backend.domain.enums.ReminderType;
import com.scopepilot.backend.domain.enums.TracePhase;
import com.scopepilot.backend.exceptions.ConflictException;
import com.scopepilot.backend.mappers.ActionMapperImpl;
import com.scopepilot.backend.mappers.AgentRunMapperImpl;
import com.scopepilot.backend.mappers.AgreementItemMapperImpl;
import com.scopepilot.backend.mappers.FindingMapperImpl;
import com.scopepilot.backend.mappers.PaymentMilestoneMapperImpl;
import com.scopepilot.backend.mappers.ProjectMapperImpl;
import com.scopepilot.backend.mappers.RateCardItemMapperImpl;
import com.scopepilot.backend.mappers.ReminderMapperImpl;
import com.scopepilot.backend.mappers.TraceStepMapperImpl;
import com.scopepilot.backend.repositories.ActionRepository;
import com.scopepilot.backend.repositories.AgentRunRepository;
import com.scopepilot.backend.repositories.AgreementItemRepository;
import com.scopepilot.backend.repositories.ApprovalTokenRepository;
import com.scopepilot.backend.repositories.FindingRepository;
import com.scopepilot.backend.repositories.MessageRepository;
import com.scopepilot.backend.repositories.PaymentMilestoneRepository;
import com.scopepilot.backend.repositories.ProjectRepository;
import com.scopepilot.backend.repositories.RateCardItemRepository;
import com.scopepilot.backend.repositories.ReminderRepository;
import com.scopepilot.backend.repositories.TraceStepRepository;
import com.scopepilot.backend.services.ProjectIngestionService;
import com.scopepilot.backend.services.impl.ActionServiceImpl;
import com.scopepilot.backend.services.impl.AgentLoopService;
import com.scopepilot.backend.services.impl.AgentRunServiceImpl;
import com.scopepilot.backend.services.impl.AgentToolRegistry;
import com.scopepilot.backend.services.impl.AgreementExtractor;
import com.scopepilot.backend.services.impl.ApprovalTokenServiceImpl;
import com.scopepilot.backend.services.impl.ChangeOrderPdfGenerator;
import com.scopepilot.backend.services.impl.DeadlineRescheduler;
import com.scopepilot.backend.services.impl.DemoSeedServiceImpl;
import com.scopepilot.backend.services.impl.DeterministicChatTriager;
import com.scopepilot.backend.services.impl.HistoryInvestigationService;
import com.scopepilot.backend.services.impl.ImpactCalculator;
import com.scopepilot.backend.services.impl.PayloadHashCalculator;
import com.scopepilot.backend.services.impl.T2ApprovalTokenGate;
import com.scopepilot.backend.services.impl.AgentToolSet;
import com.scopepilot.backend.services.impl.ProjectCascadeDeleter;
import com.scopepilot.backend.services.impl.RunEventPublisher;
import com.scopepilot.backend.services.impl.SandboxEmailSender;
import com.scopepilot.backend.services.impl.StrategyDraftComposer;
import com.scopepilot.backend.validators.DraftMessageGuardrail;
import com.scopepilot.backend.validators.FindingEvidenceValidator;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StateIntegrityTest {

    @Test
    void demoResetOnlyWipesDemoProjectsAndLeavesUserProjectsIntact() {
        Project userProject = Project.builder().id(10L).name("User Custom App").clientName("Acme")
                .hourlyRate(new BigDecimal("150000.00")).status(ProjectStatus.ACTIVE).demo(false).build();
        Project oldDemo = Project.builder().id(1L).name("Old Demo").clientName("Kopi")
                .hourlyRate(new BigDecimal("100000.00")).status(ProjectStatus.ACTIVE).demo(true)
                .demoKey("coffee-shop-landing-page").build();

        ProjectRepository projectRepo = mock(ProjectRepository.class);
        ProjectCascadeDeleter deleter = mock(ProjectCascadeDeleter.class);
        RateCardItemRepository rateCardRepo = mock(RateCardItemRepository.class);
        AgreementItemRepository agreementRepo = mock(AgreementItemRepository.class);
        PaymentMilestoneRepository milestoneRepo = mock(PaymentMilestoneRepository.class);
        MessageRepository messageRepo = mock(MessageRepository.class);

        when(projectRepo.findByOwnerKeyAndDemoTrue("default")).thenReturn(List.of(oldDemo));
        AtomicLong ids = new AtomicLong(20);
        when(projectRepo.save(any(Project.class))).thenAnswer(inv -> {
            Project p = inv.getArgument(0);
            p.setId(ids.getAndIncrement());
            return p;
        });

        var demoService = new DemoSeedServiceImpl(
                projectRepo, rateCardRepo, agreementRepo, milestoneRepo, messageRepo,
                new ProjectMapperImpl(), new RateCardItemMapperImpl(),
                new AgreementItemMapperImpl(), new PaymentMilestoneMapperImpl(), deleter);

        var reset = demoService.resetAllDemos();
        assertThat(reset.projects()).hasSize(3);
        verify(deleter).deleteProjectAndChildren(oldDemo);
        verify(deleter, never()).deleteProjectAndChildren(userProject);
    }

    @Test
    void cascadeDeleterDeletesAllTenChildTablesInStrictForeignKeyOrder() {
        ApprovalTokenRepository tokenRepo = mock(ApprovalTokenRepository.class);
        ActionRepository actionRepo = mock(ActionRepository.class);
        FindingRepository findingRepo = mock(FindingRepository.class);
        TraceStepRepository traceRepo = mock(TraceStepRepository.class);
        AgentRunRepository runRepo = mock(AgentRunRepository.class);
        MessageRepository messageRepo = mock(MessageRepository.class);
        AgreementItemRepository agreementRepo = mock(AgreementItemRepository.class);
        PaymentMilestoneRepository milestoneRepo = mock(PaymentMilestoneRepository.class);
        RateCardItemRepository rateCardRepo = mock(RateCardItemRepository.class);
        ReminderRepository reminderRepo = mock(ReminderRepository.class);
        ProjectRepository projectRepo = mock(ProjectRepository.class);

        var deleter = new ProjectCascadeDeleter(
                tokenRepo, actionRepo, findingRepo, traceRepo, runRepo, messageRepo,
                agreementRepo, milestoneRepo, rateCardRepo, reminderRepo, projectRepo);

        deleter.deleteProjectAndChildren(Project.builder().id(77L).build());

        InOrder order = inOrder(tokenRepo, actionRepo, findingRepo, traceRepo, runRepo,
                messageRepo, agreementRepo, milestoneRepo, rateCardRepo, reminderRepo, projectRepo);
        order.verify(tokenRepo).deleteByProjectId(77L);
        order.verify(actionRepo).deleteByProjectId(77L);
        order.verify(findingRepo).deleteByProjectId(77L);
        order.verify(traceRepo).deleteByProjectId(77L);
        order.verify(runRepo).deleteByProjectId(77L);
        order.verify(messageRepo).deleteByProjectId(77L);
        order.verify(agreementRepo).deleteByProjectId(77L);
        order.verify(milestoneRepo).deleteByProjectId(77L);
        order.verify(rateCardRepo).deleteByProjectId(77L);
        order.verify(reminderRepo).deleteByProjectId(77L);
        order.verify(projectRepo).deleteById(77L);
    }

    @Test
    void resumesWaitingRunForUnknownEffortCatalogItemAndUnUploadedDocumentKeepingPriorSteps() {
        ObjectMapper mapper = new ObjectMapper();
        Project project = Project.builder().id(1L).name("Promo").clientName("Studio Ragam")
                .hourlyRate(new BigDecimal("100000.00")).status(ProjectStatus.ACTIVE).build();

        List<RateCardItem> catalog = new ArrayList<>();
        List<AgreementItem> agreements = new ArrayList<>(List.of(
                AgreementItem.builder().id(1L).project(project).type(AgreementItemType.DELIVERABLE)
                        .value("Promo video").sourceQuote("1 promo video").page(1)
                        .confirmationStatus(ConfirmationStatus.CONFIRMED).build(),
                AgreementItem.builder().id(2L).project(project).type(AgreementItemType.DEADLINE)
                        .value("2027-01-15").sourceQuote("Due 2027-01-15").page(1)
                        .confirmationStatus(ConfirmationStatus.CONFIRMED).build()));
        List<Message> messages = List.of(
                Message.builder().id(10L).project(project).sentAt(LocalDateTime.of(2026, 12, 19, 12, 0))
                        .sender(MessageSender.CLIENT).content("Kerjain sesuai brief kemarin ya.").build());

        ProjectRepository projectRepo = mock(ProjectRepository.class);
        AgentRunRepository runRepo = mock(AgentRunRepository.class);
        TraceStepRepository stepRepo = mock(TraceStepRepository.class);
        RateCardItemRepository rateCardRepo = mock(RateCardItemRepository.class);
        AgreementItemRepository agreementRepo = mock(AgreementItemRepository.class);
        PaymentMilestoneRepository milestoneRepo = mock(PaymentMilestoneRepository.class);
        MessageRepository messageRepo = mock(MessageRepository.class);
        FindingRepository findingRepo = mock(FindingRepository.class);
        ReminderRepository reminderRepo = mock(ReminderRepository.class);

        when(projectRepo.findById(1L)).thenReturn(Optional.of(project));
        when(rateCardRepo.findByProjectIdOrderByIdAsc(1L)).thenAnswer(inv -> List.copyOf(catalog));
        when(rateCardRepo.save(any(RateCardItem.class))).thenAnswer(inv -> {
            RateCardItem item = inv.getArgument(0);
            item.setId((long) (catalog.size() + 1));
            catalog.add(item);
            return item;
        });
        when(agreementRepo.findByProjectIdOrderByIdAsc(1L)).thenAnswer(inv -> List.copyOf(agreements));
        when(agreementRepo.save(any(AgreementItem.class))).thenAnswer(inv -> {
            AgreementItem item = inv.getArgument(0);
            item.setId((long) (agreements.size() + 10));
            agreements.add(item);
            return item;
        });
        when(agreementRepo.saveAll(anyList())).thenAnswer(inv -> {
            List<AgreementItem> list = inv.getArgument(0);
            agreements.addAll(list);
            return list;
        });
        when(milestoneRepo.findByProjectIdOrderByIdAsc(1L)).thenReturn(List.of());
        when(messageRepo.findByProjectIdOrderBySentAtAsc(1L)).thenReturn(messages);
        when(findingRepo.findByProjectIdOrderByIdAsc(1L)).thenReturn(List.of());
        when(reminderRepo.save(any(Reminder.class))).thenAnswer(inv -> inv.getArgument(0));

        UUID runId = UUID.randomUUID();
        List<TraceStep> steps = new ArrayList<>();
        AgentRun run = AgentRun.builder()
                .id(runId).project(project).goal("Audit brief").inputPayload("{}")
                .status(AgentRunStatus.WAITING_FOR_USER).currentPhase(TracePhase.VERIFICATION)
                .phase(TracePhase.VERIFICATION).investigationStepCount(2).actionStepCount(0)
                .totalStepCount(2).maxBudget(25).usedBudget(2).partialResult(false)
                .promptTokens(0).outputTokens(0).totalTokens(0).build();
        steps.add(TraceStep.builder().id(1L).runId(runId).project(project).phase(TracePhase.TRIAGE)
                .sequenceNo(1).tool("read_chat_window").args("{}").resultSummary("Read 1").durationMs(1L).build());
        steps.add(TraceStep.builder().id(2L).runId(runId).project(project).phase(TracePhase.TRIAGE)
                .sequenceNo(2).tool("ask_user").args("{}").resultSummary("Missing brief").durationMs(1L).build());

        when(runRepo.findWithLockById(runId)).thenReturn(Optional.of(run));
        when(runRepo.findById(runId)).thenReturn(Optional.of(run));
        when(runRepo.save(any(AgentRun.class))).thenAnswer(inv -> inv.getArgument(0));
        when(stepRepo.findMaxSequenceNoByRunId(runId)).thenAnswer(inv -> steps.size());
        when(stepRepo.findByRunIdOrderBySequenceNoAsc(runId)).thenAnswer(inv -> List.copyOf(steps));
        when(stepRepo.save(any(TraceStep.class))).thenAnswer(inv -> {
            TraceStep s = inv.getArgument(0);
            s.setId((long) (steps.size() + 1));
            steps.add(s);
            return s;
        });

        var runService = new AgentRunServiceImpl(
                projectRepo, runRepo, stepRepo, rateCardRepo, agreementRepo, findingRepo,
                mock(ActionRepository.class), new AgentRunMapperImpl(), new TraceStepMapperImpl(),
                new FindingMapperImpl(), new ActionMapperImpl(), new AgreementExtractor(),
                mock(HistoryInvestigationService.class), mapper);

        // Provide initial request JSON
        run.setInputPayload("{\"goal\":\"Audit brief\",\"impactItems\":[\"Motion graphics intro\"]}");

        // Resume with BOTH missing EffortCatalog hours AND supplemental brief note
        AgentRunResumeRequest resumeReq = new AgentRunResumeRequest(
                "Add motion graphics intro (6h) and supplemental brief",
                null,
                null,
                List.of("Motion graphics intro"),
                "Motion graphics intro",
                new BigDecimal("6.00"),
                "Supplemental brief: client requested motion graphics intro.");

        var resumed = runService.prepareResume(runId, resumeReq);
        assertThat(catalog).hasSize(1);
        assertThat(catalog.getFirst().getDescription()).isEqualTo("Motion graphics intro");
        assertThat(catalog.getFirst().getStandardHours()).isEqualByComparingTo("6.00");
        assertThat(agreements.size()).isGreaterThan(2);

        var impactCalculator = new ImpactCalculator(projectRepo, rateCardRepo, agreementRepo, new BigDecimal("6"));
        var toolSet = new AgentToolSet(
                projectRepo, agreementRepo, milestoneRepo, messageRepo, rateCardRepo, reminderRepo,
                mock(ActionRepository.class), mock(ProjectIngestionService.class), impactCalculator,
                new ChangeOrderPdfGenerator(), new SandboxEmailSender(true, 0),
                mock(DeadlineRescheduler.class), new DeterministicChatTriager(), new AgreementExtractor(), null);
        var registry = new AgentToolRegistry(toolSet, new T2ApprovalTokenGate(mock(ApprovalTokenServiceImpl.class)));

        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            var loop = new AgentLoopService(
                    runService, registry, new RunEventPublisher(), executor,
                    new AgentExecutionProperties(1000), mapper, null, true);

            loop.resume(runId, 1L, resumed.originalRequest(), resumeReq);

            assertThat(run.getStatus()).isEqualTo(AgentRunStatus.COMPLETED);
            assertThat(steps.size()).isGreaterThan(2);
            assertThat(steps.get(0).getSequenceNo()).isEqualTo(1);
            assertThat(steps.get(1).getSequenceNo()).isEqualTo(2);
            assertThat(steps.get(2).getSequenceNo()).isEqualTo(3);
            assertThat(steps.stream().anyMatch(s -> s.getTool().equals("estimate_impact")
                    && s.getResultSummary().contains("6.00"))).isTrue();
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void investigationIsIdempotentAndDoubleT2ExecuteReturnsConflictWithoutReApplyingShifts() {
        Project project = Project.builder().id(1L).name("Coffee Shop").clientName("Toko Kopi")
                .hourlyRate(new BigDecimal("100000.00")).build();
        List<AgreementItem> items = List.of(
                AgreementItem.builder().id(1L).project(project).type(AgreementItemType.DELIVERABLE)
                        .value("Landing page").confirmationStatus(ConfirmationStatus.CONFIRMED).build(),
                AgreementItem.builder().id(2L).project(project).type(AgreementItemType.PRICE)
                        .value("Rp10,000,000").confirmationStatus(ConfirmationStatus.CONFIRMED).build(),
                AgreementItem.builder().id(3L).project(project).type(AgreementItemType.DEADLINE)
                        .value("2027-01-15").confirmationStatus(ConfirmationStatus.CONFIRMED).build(),
                AgreementItem.builder().id(4L).project(project).type(AgreementItemType.REVISION_LIMIT)
                        .value("2").confirmationStatus(ConfirmationStatus.CONFIRMED).revisionsUsed(0).build());
        List<PaymentMilestone> milestones = new ArrayList<>(List.of(
                PaymentMilestone.builder().id(10L).project(project).milestoneName("Termin 2")
                        .amount(new BigDecimal("5000000.00")).dueDate(LocalDate.of(2026, 12, 20))
                        .status(PaymentStatus.UNPAID).build()));
        List<Message> messages = List.of(
                Message.builder().id(101L).project(project).sentAt(LocalDateTime.of(2026, 12, 12, 9, 0))
                        .sender(MessageSender.CLIENT).content("Revisi 1: ganti tombol").build(),
                Message.builder().id(102L).project(project).sentAt(LocalDateTime.of(2026, 12, 14, 9, 0))
                        .sender(MessageSender.CLIENT).content("Revisi 2: ubah foto").build(),
                Message.builder().id(103L).project(project).sentAt(LocalDateTime.of(2026, 12, 18, 9, 0))
                        .sender(MessageSender.CLIENT).content("Revisi 3: revisi tipis header").build());

        List<Finding> findings = new ArrayList<>();
        ProjectRepository projectRepo = mock(ProjectRepository.class);
        AgreementItemRepository agreementRepo = mock(AgreementItemRepository.class);
        PaymentMilestoneRepository milestoneRepo = mock(PaymentMilestoneRepository.class);
        MessageRepository messageRepo = mock(MessageRepository.class);
        RateCardItemRepository rateCardRepo = mock(RateCardItemRepository.class);
        FindingRepository findingRepo = mock(FindingRepository.class);
        ReminderRepository reminderRepo = mock(ReminderRepository.class);

        when(projectRepo.findById(1L)).thenReturn(Optional.of(project));
        when(projectRepo.existsById(1L)).thenReturn(true);
        when(agreementRepo.findByProjectIdOrderByIdAsc(1L)).thenReturn(items);
        when(milestoneRepo.findByProjectIdOrderByIdAsc(1L)).thenReturn(milestones);
        when(messageRepo.findByProjectIdOrderBySentAtAsc(1L)).thenReturn(messages);
        when(rateCardRepo.findByProjectIdOrderByIdAsc(1L)).thenReturn(List.of());
        when(findingRepo.findByProjectIdOrderByIdAsc(1L)).thenAnswer(inv -> List.copyOf(findings));
        AtomicLong findingIds = new AtomicLong(1);
        when(findingRepo.save(any(Finding.class))).thenAnswer(inv -> {
            Finding f = inv.getArgument(0);
            if (f.getId() == null) {
                f.setId(findingIds.getAndIncrement());
                findings.add(f);
            }
            return f;
        });

        var calculator = new ImpactCalculator(projectRepo, rateCardRepo, agreementRepo, new BigDecimal("6"));
        var investigation = new HistoryInvestigationService(
                projectRepo, agreementRepo, milestoneRepo, messageRepo, findingRepo,
                new DeterministicChatTriager(), calculator, new FindingEvidenceValidator(), new ObjectMapper());

        // First run creates 2 findings (LATE_PAYMENT + REVISION_OVERAGE); second run creates 0 duplicates!
        var first = investigation.investigateHistory(1L, List.of(), LocalDate.of(2026, 12, 22));
        var second = investigation.investigateHistory(1L, List.of(), LocalDate.of(2026, 12, 22));
        assertThat(first.createdFindings()).hasSize(2);
        assertThat(second.createdFindings()).isEmpty();
        assertThat(findings).hasSize(2);

        // Execute FINALIZE_CHANGE_ORDER once and verify milestones, ledger, reminders & hidden bill update cleanly.
        Finding revFinding = findings.stream().filter(f -> f.getType() == FindingType.REVISION_OVERAGE)
                .findFirst().orElseThrow();
        Reminder reminder = Reminder.builder().id(5L).project(project).type(ReminderType.DEADLINE)
                .scheduledAt(LocalDateTime.of(2027, 1, 14, 9, 0)).status(ReminderStatus.SCHEDULED).build();
        when(reminderRepo.findByProjectIdAndStatusOrderByScheduledAtAsc(1L, ReminderStatus.SCHEDULED))
                .thenReturn(List.of(reminder));
        when(reminderRepo.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));
        when(milestoneRepo.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        Action finalizeAction = Action.builder()
                .id(88L).finding(revFinding).type(ActionType.FINALIZE_CHANGE_ORDER)
                .tier(ActionTier.T2).status(ActionStatus.DRAFT).draftContent("CO #1")
                .payloadHash(PayloadHashCalculator.sha256("CO #1")).build();
        ActionRepository actionRepo = mock(ActionRepository.class);
        when(actionRepo.findWithLockById(88L)).thenReturn(Optional.of(finalizeAction));
        when(actionRepo.findWithProjectById(88L)).thenReturn(Optional.of(finalizeAction));
        when(actionRepo.saveAndFlush(any(Action.class))).thenAnswer(inv -> inv.getArgument(0));
        when(actionRepo.save(any(Action.class))).thenAnswer(inv -> inv.getArgument(0));

        TraceStepRepository traceRepo = mock(TraceStepRepository.class);
        when(traceRepo.save(any(TraceStep.class))).thenAnswer(inv -> inv.getArgument(0));

        var tokenService = new ApprovalTokenServiceImpl(actionRepo);
        var rescheduler = new DeadlineRescheduler(
                agreementRepo, reminderRepo, milestoneRepo, calculator, new ReminderMapperImpl());
        var toolSet = new AgentToolSet(
                projectRepo, agreementRepo, milestoneRepo, messageRepo, rateCardRepo, reminderRepo,
                actionRepo, mock(ProjectIngestionService.class), calculator,
                new ChangeOrderPdfGenerator(), new SandboxEmailSender(true, 0), rescheduler);
        var registry = new AgentToolRegistry(toolSet, new T2ApprovalTokenGate(tokenService));

        TransactionTemplate txTemplate = mock(TransactionTemplate.class);
        when(txTemplate.execute(any())).thenAnswer(inv -> ((TransactionCallback<?>) inv.getArgument(0))
                .doInTransaction(mock(TransactionStatus.class)));

        var actionService = new ActionServiceImpl(
                projectRepo, findingRepo, actionRepo, traceRepo, new ActionMapperImpl(),
                tokenService, new StrategyDraftComposer(), new DraftMessageGuardrail(),
                new ChangeOrderPdfGenerator(), registry, new RunEventPublisher(), txTemplate);

        var approved = actionService.approveAction(88L);
        var executed = actionService.executeAction(88L,
                new ActionExecuteRequest(approved.approvalToken(), approved.payloadHash(), null, null, null, null));

        assertThat(executed.executed()).isTrue();
        assertThat(finalizeAction.getStatus()).isEqualTo(ActionStatus.EXECUTED);
        assertThat(revFinding.getStatus()).isEqualTo(FindingStatus.RESOLVED);
        // Price updated: 10,000,000 + 200,000; Milestone Termin 2 updated: 5,000,000 + 200,000; Deadline: +1 day; Hidden bill drops to 0h
        assertThat(items.get(1).getValue()).isEqualTo("Rp10,200,000");
        assertThat(items.get(2).getValue()).isEqualTo("2027-01-16");
        assertThat(milestones.getFirst().getAmount()).isEqualByComparingTo("5200000.00");
        assertThat(reminder.getScheduledAt()).isEqualTo(LocalDateTime.of(2027, 1, 15, 9, 0));
        assertThat(investigation.computeHiddenBill(1L).totalUnbilledHours()).isEqualByComparingTo("0.00");

        // Double-click execute must fail with 409 ConflictException without re-applying shifts
        assertThatThrownBy(() -> actionService.executeAction(88L,
                new ActionExecuteRequest(approved.approvalToken(), approved.payloadHash(), null, null, null, null)))
                .isInstanceOf(ConflictException.class);
        assertThat(milestones.getFirst().getAmount()).isEqualByComparingTo("5200000.00");
    }
}
