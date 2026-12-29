package com.scopepilot.backend;

import com.scopepilot.backend.domain.dto.ActionExecuteRequest;
import com.scopepilot.backend.domain.entities.Action;
import com.scopepilot.backend.domain.entities.ApprovalToken;
import com.scopepilot.backend.domain.entities.Finding;
import com.scopepilot.backend.domain.entities.Project;
import com.scopepilot.backend.domain.entities.TraceStep;
import com.scopepilot.backend.domain.enums.ActionStatus;
import com.scopepilot.backend.domain.enums.ActionTier;
import com.scopepilot.backend.domain.enums.ActionType;
import com.scopepilot.backend.domain.enums.FindingStatus;
import com.scopepilot.backend.domain.enums.FindingType;
import com.scopepilot.backend.exceptions.ApprovalRequiredException;
import com.scopepilot.backend.mappers.ActionMapperImpl;
import com.scopepilot.backend.repositories.ActionRepository;
import com.scopepilot.backend.repositories.ApprovalTokenRepository;
import com.scopepilot.backend.repositories.FindingRepository;
import com.scopepilot.backend.repositories.ProjectRepository;
import com.scopepilot.backend.repositories.TraceStepRepository;
import com.scopepilot.backend.services.impl.ActionServiceImpl;
import com.scopepilot.backend.services.impl.AgentToolRegistry;
import com.scopepilot.backend.services.impl.ApprovalTokenServiceImpl;
import com.scopepilot.backend.services.impl.ChangeOrderPdfGenerator;
import com.scopepilot.backend.services.impl.PayloadHashCalculator;
import com.scopepilot.backend.services.impl.RunEventPublisher;
import com.scopepilot.backend.services.impl.StrategyDraftComposer;
import com.scopepilot.backend.validators.DraftMessageGuardrail;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ApprovalTokenTableAndRecoveryTest {

    @Test
    void approvalTokenTableStoresHashedSingleUseTokenAndEnforcesReplayAndPostFailureState() throws Exception {
        Project project = Project.builder().id(1L).name("Coffee Shop").clientName("Toko Kopi").build();
        Finding finding = Finding.builder().id(5L).project(project).type(FindingType.OUT_OF_SCOPE)
                .status(FindingStatus.OPEN).build();
        Action action = Action.builder()
                .id(55L)
                .finding(finding)
                .type(ActionType.FINALIZE_CHANGE_ORDER)
                .tier(ActionTier.T2)
                .status(ActionStatus.DRAFT)
                .draftContent("Change order #1")
                .payloadHash(PayloadHashCalculator.sha256("Change order #1"))
                .build();

        ActionRepository actionRepo = mock(ActionRepository.class);
        ApprovalTokenRepository tokenRepo = mock(ApprovalTokenRepository.class);
        List<ApprovalToken> storedTokens = new ArrayList<>();

        when(actionRepo.findWithLockById(55L)).thenReturn(Optional.of(action));
        when(actionRepo.findWithProjectById(55L)).thenReturn(Optional.of(action));
        when(actionRepo.saveAndFlush(any(Action.class))).thenAnswer(inv -> inv.getArgument(0));
        when(actionRepo.save(any(Action.class))).thenAnswer(inv -> inv.getArgument(0));
        when(tokenRepo.findByActionIdAndUsedFalse(55L))
                .thenAnswer(inv -> storedTokens.stream().filter(t -> !t.isUsed()).toList());
        when(tokenRepo.saveAndFlush(any(ApprovalToken.class))).thenAnswer(inv -> {
            ApprovalToken token = inv.getArgument(0);
            if (!storedTokens.contains(token)) {
                storedTokens.add(token);
            }
            return token;
        });
        when(tokenRepo.findByActionIdAndTokenHash(eq(55L), any()))
                .thenAnswer(inv -> {
                    String hash = inv.getArgument(1);
                    return storedTokens.stream().filter(t -> t.getTokenHash().equals(hash)).findFirst();
                });

        Clock clock = Clock.fixed(Instant.parse("2026-12-29T10:00:00Z"), ZoneId.of("UTC"));
        var tokenService = new ApprovalTokenServiceImpl(actionRepo, tokenRepo, clock, 10L);

        Action approved = tokenService.approveAndMint(55L);
        String rawToken = approved.getApprovalTokenId();
        assertThat(storedTokens).hasSize(1);
        assertThat(storedTokens.getFirst().getTokenHash()).isEqualTo(PayloadHashCalculator.sha256(rawToken));
        assertThat(storedTokens.getFirst().isUsed()).isFalse();

        // Consuming succeeds once and marks ApprovalToken row used=true.
        tokenService.verifyAndConsumeT2(55L, rawToken, approved.getPayloadHash());
        assertThat(storedTokens.getFirst().isUsed()).isTrue();
        assertThat(storedTokens.getFirst().getUsedAt()).isNotNull();

        // Replay must fail even if action status is still APPROVED.
        assertThatThrownBy(() -> tokenService.verifyAndConsumeT2(55L, rawToken, approved.getPayloadHash()))
                .isInstanceOf(ApprovalRequiredException.class)
                .hasMessageContaining("used");

        // Re-approve, simulate post-token-consumption exception in tool -> ActionService must mark FAILED (not APPROVED).
        Action reapproved = tokenService.approveAndMint(55L);
        String secondToken = reapproved.getApprovalTokenId();

        AgentToolRegistry registry = mock(AgentToolRegistry.class);
        when(registry.execute(eq("finalize_change_order"), any(), anyMap())).thenAnswer(inv -> {
            tokenService.verifyAndConsumeT2(55L, secondToken, reapproved.getPayloadHash());
            throw new IllegalStateException("Downstream DB lock timeout");
        });
        TraceStepRepository traceRepo = mock(TraceStepRepository.class);
        when(traceRepo.save(any(TraceStep.class))).thenAnswer(inv -> inv.getArgument(0));
        TransactionTemplate txTemplate = mock(TransactionTemplate.class);
        when(txTemplate.execute(any())).thenAnswer(inv -> ((TransactionCallback<?>) inv.getArgument(0))
                .doInTransaction(mock(TransactionStatus.class)));

        var actionService = new ActionServiceImpl(
                mock(ProjectRepository.class), mock(FindingRepository.class), actionRepo,
                traceRepo, new ActionMapperImpl(), tokenService,
                new StrategyDraftComposer(), new DraftMessageGuardrail(), new ChangeOrderPdfGenerator(),
                registry, new RunEventPublisher(), txTemplate);

        var execution = actionService.executeAction(55L,
                new ActionExecuteRequest(secondToken, reapproved.getPayloadHash(), null, null, null, null));

        assertThat(execution.executed()).isFalse();
        assertThat(execution.action().status()).isEqualTo(ActionStatus.FAILED);
        assertThat(execution.action().errorMessage()).contains("Downstream DB lock timeout");
    }
}
