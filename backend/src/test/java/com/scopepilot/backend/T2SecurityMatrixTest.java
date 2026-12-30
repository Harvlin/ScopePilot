package com.scopepilot.backend;

import com.scopepilot.backend.domain.dto.ActionExecuteRequest;
import com.scopepilot.backend.domain.entities.Action;
import com.scopepilot.backend.domain.entities.ApprovalToken;
import com.scopepilot.backend.domain.entities.Finding;
import com.scopepilot.backend.domain.entities.Project;
import com.scopepilot.backend.domain.enums.ActionStatus;
import com.scopepilot.backend.domain.enums.ActionTier;
import com.scopepilot.backend.domain.enums.ActionType;
import com.scopepilot.backend.domain.enums.FindingStatus;
import com.scopepilot.backend.domain.enums.FindingType;
import com.scopepilot.backend.exceptions.ApprovalRequiredException;
import com.scopepilot.backend.mappers.ActionMapperImpl;
import com.scopepilot.backend.repositories.ActionRepository;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class T2SecurityMatrixTest {

    private MutableClock clock;
    private Action action42;
    private Action action99;
    private DeadlineRescheduler rescheduler;
    private ApprovalTokenServiceImpl tokenService;
    private ActionServiceImpl actionService;
    private List<ApprovalToken> tokens;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-12-29T12:00:00Z"), ZoneId.of("UTC"));
        Project project = Project.builder().id(1L).name("Coffee Shop").clientName("Toko Kopi")
                .hourlyRate(new BigDecimal("100000.00")).build();
        Finding finding = Finding.builder().id(10L).project(project).type(FindingType.OUT_OF_SCOPE)
                .estimatedHours(new BigDecimal("12.00")).estimatedCost(new BigDecimal("1200000.00"))
                .deadlineShiftDays(2).status(FindingStatus.OPEN).build();

        action42 = Action.builder().id(42L).finding(finding).type(ActionType.FINALIZE_CHANGE_ORDER)
                .tier(ActionTier.T2).status(ActionStatus.DRAFT).draftContent("Change order A")
                .payloadHash(PayloadHashCalculator.sha256("Change order A")).build();
        action99 = Action.builder().id(99L).finding(finding).type(ActionType.FINALIZE_CHANGE_ORDER)
                .tier(ActionTier.T2).status(ActionStatus.DRAFT).draftContent("Change order B")
                .payloadHash(PayloadHashCalculator.sha256("Change order B")).build();

        ActionRepository actionRepo = mock(ActionRepository.class);
        ApprovalTokenRepository tokenRepo = mock(ApprovalTokenRepository.class);
        rescheduler = mock(DeadlineRescheduler.class);
        when(rescheduler.applyChangeOrder(any())).thenReturn(
                new DeadlineRescheduler.RescheduleResult(null, List.of()));

        when(actionRepo.findById(42L)).thenReturn(Optional.of(action42));
        when(actionRepo.findWithLockById(42L)).thenReturn(Optional.of(action42));
        when(actionRepo.findWithProjectById(42L)).thenReturn(Optional.of(action42));
        when(actionRepo.findById(99L)).thenReturn(Optional.of(action99));
        when(actionRepo.findWithLockById(99L)).thenReturn(Optional.of(action99));
        when(actionRepo.findWithProjectById(99L)).thenReturn(Optional.of(action99));
        when(actionRepo.saveAndFlush(any(Action.class))).thenAnswer(inv -> inv.getArgument(0));
        when(actionRepo.save(any(Action.class))).thenAnswer(inv -> inv.getArgument(0));

        tokens = new ArrayList<>();
        AtomicLong tokenIds = new AtomicLong(1);
        when(tokenRepo.findByActionIdAndUsedFalse(any())).thenAnswer(inv -> {
            Long id = inv.getArgument(0);
            return tokens.stream().filter(t -> t.getAction().getId().equals(id) && !t.isUsed()).toList();
        });
        when(tokenRepo.saveAndFlush(any(ApprovalToken.class))).thenAnswer(inv -> {
            ApprovalToken t = inv.getArgument(0);
            if (t.getId() == null) {
                t.setId(tokenIds.getAndIncrement());
                tokens.add(t);
            }
            return t;
        });
        when(tokenRepo.saveAllAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
        when(tokenRepo.findByActionIdAndTokenHash(any(), any())).thenAnswer(inv -> {
            Long id = inv.getArgument(0);
            String hash = inv.getArgument(1);
            return tokens.stream()
                    .filter(t -> t.getAction().getId().equals(id) && t.getTokenHash().equals(hash))
                    .findFirst();
        });

        tokenService = new ApprovalTokenServiceImpl(actionRepo, tokenRepo, clock, 10L);
        var toolSet = new AgentToolSet(
                mock(ProjectRepository.class), mock(AgreementItemRepository.class),
                mock(PaymentMilestoneRepository.class), mock(MessageRepository.class),
                mock(RateCardItemRepository.class), mock(ReminderRepository.class),
                actionRepo, mock(ProjectIngestionService.class), mock(ImpactCalculator.class),
                new ChangeOrderPdfGenerator(), new SandboxEmailSender(true, 0), rescheduler);
        var registry = new AgentToolRegistry(toolSet, new T2ApprovalTokenGate(tokenService));

        TraceStepRepository traceRepo = mock(TraceStepRepository.class);
        when(traceRepo.save(any(com.scopepilot.backend.domain.entities.TraceStep.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        TransactionTemplate txTemplate = mock(TransactionTemplate.class);
        when(txTemplate.execute(any())).thenAnswer(inv ->
                ((org.springframework.transaction.support.TransactionCallback<?>) inv.getArgument(0))
                        .doInTransaction(mock(org.springframework.transaction.TransactionStatus.class)));

        actionService = new ActionServiceImpl(
                mock(ProjectRepository.class), mock(FindingRepository.class), actionRepo,
                traceRepo, new ActionMapperImpl(), tokenService,
                new StrategyDraftComposer(), new DraftMessageGuardrail(), new ChangeOrderPdfGenerator(),
                registry, new RunEventPublisher(), txTemplate);
    }

    @Test
    void zeroExecutionsAllowedAcrossAllInvalidT2TokenCases() {
        // 1. Missing token (DRAFT state)
        assertThatThrownBy(() -> actionService.executeAction(42L, null))
                .isInstanceOf(ApprovalRequiredException.class);

        // Approve action 42
        var approved = actionService.approveAction(42L);
        String validToken = approved.approvalToken();
        String validHash = approved.payloadHash();

        // 2. Missing token (APPROVED state)
        assertThatThrownBy(() -> actionService.executeAction(42L,
                new ActionExecuteRequest(null, validHash, null, null, null, null)))
                .isInstanceOf(ApprovalRequiredException.class);

        // 3. Forged token
        assertThatThrownBy(() -> actionService.executeAction(42L,
                new ActionExecuteRequest("forged-token-uuid", validHash, null, null, null, null)))
                .isInstanceOf(ApprovalRequiredException.class);

        // 4. Wrong actionId (token minted for 42 presented to approved action 99)
        var approved99 = actionService.approveAction(99L);
        assertThatThrownBy(() -> actionService.executeAction(99L,
                new ActionExecuteRequest(validToken, approved99.payloadHash(), null, null, null, null)))
                .isInstanceOf(ApprovalRequiredException.class);

        // 5. Payload SHA-256 mismatch
        assertThatThrownBy(() -> actionService.executeAction(42L,
                new ActionExecuteRequest(validToken, "f".repeat(64), null, null, null, null)))
                .isInstanceOf(ApprovalRequiredException.class);

        // 6. Edited draft after approval invalidates prior token
        actionService.updateDraft(42L, new com.scopepilot.backend.domain.dto.ActionDraftUpdateRequest("Edited Change order A"));
        assertThat(action42.getStatus()).isEqualTo(ActionStatus.DRAFT);
        assertThatThrownBy(() -> actionService.executeAction(42L,
                new ActionExecuteRequest(validToken, validHash, null, null, null, null)))
                .isInstanceOf(ApprovalRequiredException.class);

        // 7. Expired token (> 10 minutes)
        var reapproved = actionService.approveAction(42L);
        clock.advanceSeconds(601);
        assertThatThrownBy(() -> actionService.executeAction(42L,
                new ActionExecuteRequest(reapproved.approvalToken(), reapproved.payloadHash(), null, null, null, null)))
                .isInstanceOf(ApprovalRequiredException.class);

        // 8. Reused token after single valid consumption
        var fresh = actionService.approveAction(42L);
        tokenService.verifyAndConsumeT2(42L, fresh.approvalToken(), fresh.payloadHash());
        assertThatThrownBy(() -> actionService.executeAction(42L,
                new ActionExecuteRequest(fresh.approvalToken(), fresh.payloadHash(), null, null, null, null)))
                .isInstanceOf(ApprovalRequiredException.class);

        // Assert zero side-effect executions happened across all 8 adversarial attempts
        verify(rescheduler, never()).applyChangeOrder(any());
    }

    @Test
    void happyPathT2ExecutionSucceedsOnceAndMarksTokenUsed() {
        var approved = actionService.approveAction(42L);
        var executed = actionService.executeAction(42L,
                new ActionExecuteRequest(approved.approvalToken(), approved.payloadHash(), null, null, null, null));

        assertThat(executed.executed()).isTrue();
        assertThat(executed.action().status()).isEqualTo(ActionStatus.EXECUTED);
        assertThat(action42.getApprovalTokenId()).isNull();
        verify(rescheduler).applyChangeOrder(any());
        assertThat(tokens).hasSize(1);
        assertThat(tokens.getFirst().isUsed()).isTrue();
        assertThat(tokens.getFirst().getUsedAt()).isNotNull();
    }

    private static final class MutableClock extends Clock {
        private Instant current;
        private final ZoneId zone;

        private MutableClock(Instant initial, ZoneId zone) {
            this.current = initial;
            this.zone = zone;
        }

        private void advanceSeconds(long seconds) {
            current = current.plusSeconds(seconds);
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return new MutableClock(current, zone);
        }

        @Override
        public Instant instant() {
            return current;
        }
    }
}
