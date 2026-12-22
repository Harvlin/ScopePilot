package com.scopepilot.backend;

import com.scopepilot.backend.domain.dto.ActionCreateRequest;
import com.scopepilot.backend.domain.dto.StrategySelectionRequest;
import com.scopepilot.backend.domain.entities.Action;
import com.scopepilot.backend.domain.entities.Finding;
import com.scopepilot.backend.domain.entities.Project;
import com.scopepilot.backend.domain.enums.ActionStatus;
import com.scopepilot.backend.domain.enums.ActionTier;
import com.scopepilot.backend.domain.enums.ActionType;
import com.scopepilot.backend.domain.enums.FindingStatus;
import com.scopepilot.backend.domain.enums.FindingType;
import com.scopepilot.backend.domain.enums.MessageTone;
import com.scopepilot.backend.domain.enums.ResolvedStrategy;
import com.scopepilot.backend.exceptions.InvalidRequestException;
import com.scopepilot.backend.mappers.ActionMapperImpl;
import com.scopepilot.backend.repositories.ActionRepository;
import com.scopepilot.backend.repositories.FindingRepository;
import com.scopepilot.backend.repositories.ProjectRepository;
import com.scopepilot.backend.repositories.TraceStepRepository;
import com.scopepilot.backend.services.ApprovalTokenService;
import com.scopepilot.backend.services.impl.ActionServiceImpl;
import com.scopepilot.backend.services.impl.AgentToolRegistry;
import com.scopepilot.backend.services.impl.ChangeOrderPdfGenerator;
import com.scopepilot.backend.services.impl.RunEventPublisher;
import com.scopepilot.backend.services.impl.StrategyDraftComposer;
import com.scopepilot.backend.validators.DraftMessageGuardrail;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StrategyDraftAndGuardrailTest {

    private ActionServiceImpl actionService;
    private Finding implicitFinding;

    @BeforeEach
    void setUp() {
        ProjectRepository projects = mock(ProjectRepository.class);
        FindingRepository findings = mock(FindingRepository.class);
        ActionRepository actions = mock(ActionRepository.class);

        Project project = Project.builder()
                .id(1L)
                .name("Coffee Shop Landing Page")
                .clientName("Toko Kopi")
                .hourlyRate(new BigDecimal("100000.00"))
                .build();
        implicitFinding = Finding.builder()
                .id(5L)
                .project(project)
                .type(FindingType.IMPLICIT_COMMITMENT)
                .estimatedHours(new BigDecimal("12.00"))
                .estimatedCost(new BigDecimal("1200000.00"))
                .deadlineShiftDays(2)
                .status(FindingStatus.OPEN)
                .build();

        when(projects.existsById(1L)).thenReturn(true);
        when(findings.findByIdAndProjectId(5L, 1L)).thenReturn(Optional.of(implicitFinding));
        when(findings.save(any(Finding.class))).thenAnswer(inv -> inv.getArgument(0));
        AtomicLong ids = new AtomicLong(100);
        when(actions.save(any(Action.class))).thenAnswer(inv -> {
            Action a = inv.getArgument(0);
            a.setId(ids.getAndIncrement());
            return a;
        });

        actionService = new ActionServiceImpl(
                projects,
                findings,
                actions,
                mock(TraceStepRepository.class),
                new ActionMapperImpl(),
                mock(ApprovalTokenService.class),
                new StrategyDraftComposer(),
                new DraftMessageGuardrail(),
                new ChangeOrderPdfGenerator(),
                mock(AgentToolRegistry.class),
                new RunEventPublisher(),
                mock(TransactionTemplate.class));
    }

    @Test
    void implicitCommitmentRequiresStrategyBeforeDraftingMessage() {
        assertThatThrownBy(() -> actionService.createAction(
                1L, 5L, new ActionCreateRequest(ActionType.DRAFT_MESSAGE, MessageTone.WARM, null, null)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("strategy");
    }

    @Test
    void politelyResetGeneratesChangeOrderReplyAndT2ActionsWithTone() {
        var actions = actionService.selectStrategy(
                1L, 5L, new StrategySelectionRequest(ResolvedStrategy.POLITELY_RESET, MessageTone.WARM));

        assertThat(implicitFinding.getResolvedStrategy()).isEqualTo(ResolvedStrategy.POLITELY_RESET);
        assertThat(actions).hasSize(4);
        assertThat(actions).allMatch(a -> a.status() == ActionStatus.DRAFT);
        assertThat(actions.stream().filter(a -> a.tier() == ActionTier.T2).map(a -> a.type()))
                .containsExactlyInAnyOrder(ActionType.FINALIZE_CHANGE_ORDER, ActionType.SEND_EMAIL);
        assertThat(actions.stream().filter(a -> a.type() == ActionType.DRAFT_MESSAGE).findFirst().orElseThrow()
                .draftContent())
                .contains("Toko Kopi")
                .contains("goodwill adjustment")
                .contains("Estimate only, not legal advice.");
    }

    @Test
    void guardrailBlocksThreatsAndLegalClaims() {
        assertThatThrownBy(() -> actionService.createAction(
                1L,
                5L,
                new ActionCreateRequest(
                        ActionType.DRAFT_MESSAGE,
                        MessageTone.FIRM,
                        ResolvedStrategy.POLITELY_RESET,
                        "Pay now or I will file a lawsuit against you.")))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("guardrail");
    }
}
