package com.scopepilot.backend;

import com.scopepilot.backend.domain.entities.Action;
import com.scopepilot.backend.domain.entities.AgentRun;
import com.scopepilot.backend.domain.entities.Finding;
import com.scopepilot.backend.domain.entities.Project;
import com.scopepilot.backend.domain.entities.TraceStep;
import com.scopepilot.backend.domain.enums.ActionStatus;
import com.scopepilot.backend.domain.enums.ActionTier;
import com.scopepilot.backend.domain.enums.ActionType;
import com.scopepilot.backend.domain.enums.AgentRunStatus;
import com.scopepilot.backend.domain.enums.FindingStatus;
import com.scopepilot.backend.domain.enums.FindingType;
import com.scopepilot.backend.domain.enums.TracePhase;
import com.scopepilot.backend.exceptions.ConflictException;
import com.scopepilot.backend.exceptions.GlobalExceptionHandler;
import com.scopepilot.backend.mappers.ActionMapperImpl;
import com.scopepilot.backend.mappers.AgentRunMapperImpl;
import com.scopepilot.backend.mappers.FindingMapperImpl;
import com.scopepilot.backend.mappers.TraceStepMapperImpl;
import com.scopepilot.backend.repositories.ActionRepository;
import com.scopepilot.backend.repositories.AgentRunRepository;
import com.scopepilot.backend.repositories.AgreementItemRepository;
import com.scopepilot.backend.repositories.FindingRepository;
import com.scopepilot.backend.repositories.MessageRepository;
import com.scopepilot.backend.repositories.PaymentMilestoneRepository;
import com.scopepilot.backend.repositories.ProjectRepository;
import com.scopepilot.backend.repositories.RateCardItemRepository;
import com.scopepilot.backend.repositories.ReminderRepository;
import com.scopepilot.backend.repositories.TraceStepRepository;
import com.scopepilot.backend.services.ProjectIngestionService;
import com.scopepilot.backend.services.impl.AgentRunServiceImpl;
import com.scopepilot.backend.services.impl.AgentToolContext;
import com.scopepilot.backend.services.impl.AgentToolRegistry;
import com.scopepilot.backend.services.impl.AgreementExtractor;
import com.scopepilot.backend.services.impl.ChangeOrderPdfGenerator;
import com.scopepilot.backend.services.impl.DeadlineRescheduler;
import com.scopepilot.backend.services.impl.DeterministicChatTriager;
import com.scopepilot.backend.services.impl.HistoryInvestigationService;
import com.scopepilot.backend.services.impl.ImpactCalculator;
import com.scopepilot.backend.services.impl.DenyByDefaultApprovalGate;
import com.scopepilot.backend.services.impl.AgentToolSet;
import com.scopepilot.backend.services.impl.SandboxEmailSender;
import com.scopepilot.backend.validators.FindingEvidenceValidator;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RunExportObservabilityTest {

    @Test
    void pdfFailureToggleRecoversOnOneFailureAndFallsBackOnTwoFailures() throws Exception {
        Project project = Project.builder().id(1L).name("Coffee Shop").clientName("Toko Kopi")
                .hourlyRate(new BigDecimal("100000.00")).build();
        Finding finding = Finding.builder().id(5L).project(project).type(FindingType.OUT_OF_SCOPE)
                .estimatedHours(new BigDecimal("4.00")).estimatedCost(new BigDecimal("400000.00"))
                .deadlineShiftDays(1).status(FindingStatus.OPEN).build();
        Action action = Action.builder().id(77L).finding(finding).type(ActionType.DRAFT_CHANGE_ORDER)
                .tier(ActionTier.T1).status(ActionStatus.DRAFT).draftContent("Add 1 section").build();
        ActionRepository actionRepo = mock(ActionRepository.class);
        when(actionRepo.findWithProjectById(77L)).thenReturn(Optional.of(action));

        var singleFailureToolSet = new AgentToolSet(
                mock(ProjectRepository.class), mock(AgreementItemRepository.class),
                mock(PaymentMilestoneRepository.class), mock(MessageRepository.class),
                mock(RateCardItemRepository.class), mock(ReminderRepository.class),
                actionRepo, mock(ProjectIngestionService.class), mock(ImpactCalculator.class),
                new ChangeOrderPdfGenerator(1), new SandboxEmailSender(true, 0),
                mock(DeadlineRescheduler.class));
        var retrySucceeded = new AgentToolRegistry(singleFailureToolSet, new DenyByDefaultApprovalGate())
                .execute("draft_change_order", new AgentToolContext(UUID.randomUUID(), 1L, null),
                        Map.of("actionId", 77L));
        assertThat(retrySucceeded.data().get("attempts")).isEqualTo(2);
        assertThat((Integer) retrySucceeded.data().get("pdfSizeBytes")).isGreaterThan(100);

        var twoFailureToolSet = new AgentToolSet(
                mock(ProjectRepository.class), mock(AgreementItemRepository.class),
                mock(PaymentMilestoneRepository.class), mock(MessageRepository.class),
                mock(RateCardItemRepository.class), mock(ReminderRepository.class),
                actionRepo, mock(ProjectIngestionService.class), mock(ImpactCalculator.class),
                new ChangeOrderPdfGenerator(2), new SandboxEmailSender(true, 0),
                mock(DeadlineRescheduler.class));
        var fellBack = new AgentToolRegistry(twoFailureToolSet, new DenyByDefaultApprovalGate())
                .execute("draft_change_order", new AgentToolContext(UUID.randomUUID(), 1L, null),
                        Map.of("actionId", 77L));
        assertThat(fellBack.data().get("fallbackChannel")).isEqualTo("PLAIN_TEXT_CHANGE_ORDER");
        assertThat((String) fellBack.data().get("copyPasteText")).contains("Estimate only, not legal advice.");
    }

    @Test
    void exportRunReturnsRunMetricsOrderedTraceFindingsActionsAndHiddenBill() {
        UUID runId = UUID.randomUUID();
        Project project = Project.builder().id(1L).name("Coffee Shop").clientName("Toko Kopi")
                .hourlyRate(new BigDecimal("100000.00")).build();
        AgentRun run = AgentRun.builder()
                .id(runId).project(project).goal("Audit chat").inputPayload("{}")
                .status(AgentRunStatus.COMPLETED).investigationStepCount(3).actionStepCount(2)
                .totalStepCount(5).maxBudget(25).usedBudget(5).partialResult(false)
                .promptTokens(400).outputTokens(95).totalTokens(495).totalDurationMs(1240L).build();
        TraceStep step = TraceStep.builder().id(1L).runId(runId).project(project)
                .phase(TracePhase.TRIAGE).sequenceNo(1).tool("triage_candidates").args("{}")
                .resultSummary("Found 3").durationMs(12L).remainingBudget(24).build();
        Finding finding = Finding.builder().id(10L).project(project).type(FindingType.OUT_OF_SCOPE)
                .estimatedHours(new BigDecimal("12.00")).estimatedCost(new BigDecimal("1200000.00"))
                .deadlineShiftDays(2).status(FindingStatus.OPEN).build();
        Action action = Action.builder().id(20L).finding(finding).type(ActionType.DRAFT_CHANGE_ORDER)
                .tier(ActionTier.T1).status(ActionStatus.DRAFT).draftContent("CO Draft").build();

        ProjectRepository projectRepo = mock(ProjectRepository.class);
        AgentRunRepository runRepo = mock(AgentRunRepository.class);
        TraceStepRepository stepRepo = mock(TraceStepRepository.class);
        FindingRepository findingRepo = mock(FindingRepository.class);
        ActionRepository actionRepo = mock(ActionRepository.class);

        when(projectRepo.existsById(1L)).thenReturn(true);
        when(runRepo.findById(runId)).thenReturn(Optional.of(run));
        when(stepRepo.findByRunIdOrderBySequenceNoAsc(runId)).thenReturn(List.of(step));
        when(findingRepo.findByProjectIdOrderByIdAsc(1L)).thenReturn(List.of(finding));
        when(actionRepo.findByFindingProjectIdOrderByIdAsc(1L)).thenReturn(List.of(action));

        var investigation = new HistoryInvestigationService(
                projectRepo, mock(AgreementItemRepository.class), mock(PaymentMilestoneRepository.class),
                mock(MessageRepository.class), findingRepo, new DeterministicChatTriager(),
                mock(ImpactCalculator.class), new FindingEvidenceValidator(), new ObjectMapper());

        var runService = new AgentRunServiceImpl(
                projectRepo, runRepo, stepRepo, mock(RateCardItemRepository.class),
                mock(AgreementItemRepository.class), findingRepo, actionRepo,
                new AgentRunMapperImpl(), new TraceStepMapperImpl(),
                new FindingMapperImpl(), new ActionMapperImpl(),
                new AgreementExtractor(), investigation, new ObjectMapper());

        var export = runService.exportRun(runId);
        assertThat(export.run().promptTokens()).isEqualTo(400);
        assertThat(export.run().outputTokens()).isEqualTo(95);
        assertThat(export.run().totalTokens()).isEqualTo(495);
        assertThat(export.run().totalDurationMs()).isEqualTo(1240L);
        assertThat(export.traceSteps()).hasSize(1);
        assertThat(export.findings()).hasSize(1);
        assertThat(export.actions()).hasSize(1);
        assertThat(export.hiddenBill().totalUnbilledHours()).isEqualByComparingTo("12.00");
        assertThat(export.disclaimer()).isEqualTo("Estimate only, not legal advice.");

        var conflict = new GlobalExceptionHandler().handleConflict(
                new ConflictException("Already executed"),
                new MockHttpServletRequest("POST", "/api/v1/actions/20/execute"));
        assertThat(conflict.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(conflict.getBody().status()).isEqualTo(409);
    }
}
