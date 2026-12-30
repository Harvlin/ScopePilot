package com.scopepilot.backend;

import com.scopepilot.backend.domain.dto.AgentRunStartRequest;
import com.scopepilot.backend.domain.enums.ActionTier;
import com.scopepilot.backend.exceptions.ApprovalRequiredException;
import com.scopepilot.backend.repositories.ActionRepository;
import com.scopepilot.backend.repositories.AgreementItemRepository;
import com.scopepilot.backend.repositories.MessageRepository;
import com.scopepilot.backend.repositories.PaymentMilestoneRepository;
import com.scopepilot.backend.repositories.ProjectRepository;
import com.scopepilot.backend.repositories.RateCardItemRepository;
import com.scopepilot.backend.repositories.ReminderRepository;
import com.scopepilot.backend.services.ProjectIngestionService;
import com.scopepilot.backend.services.impl.AgentToolContext;
import com.scopepilot.backend.services.impl.AgentToolRegistry;
import com.scopepilot.backend.services.impl.ChangeOrderPdfGenerator;
import com.scopepilot.backend.services.impl.DeadlineRescheduler;
import com.scopepilot.backend.services.impl.FunctionalAgentTool;
import com.scopepilot.backend.services.impl.ImpactCalculator;
import com.scopepilot.backend.services.impl.DenyByDefaultApprovalGate;
import com.scopepilot.backend.services.impl.AgentToolSet;
import com.scopepilot.backend.services.impl.SandboxEmailSender;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class DenyByDefaultApprovalGateTest {

    @Test
    void registryDefinesAllFourteenDec29PrdTools() {
        var toolSet = new AgentToolSet(
                mock(ProjectRepository.class),
                mock(AgreementItemRepository.class),
                mock(PaymentMilestoneRepository.class),
                mock(MessageRepository.class),
                mock(RateCardItemRepository.class),
                mock(ReminderRepository.class),
                mock(ActionRepository.class),
                mock(ProjectIngestionService.class),
                mock(ImpactCalculator.class),
                mock(ChangeOrderPdfGenerator.class),
                mock(SandboxEmailSender.class),
                mock(DeadlineRescheduler.class));

        var definitions = toolSet.tools();

        assertThat(definitions).hasSize(14);
        assertThat(definitions.stream().map(tool -> tool.name()))
                .contains("triage_candidates", "match_clauses", "estimate_impact");
        assertThat(definitions.stream().filter(tool -> tool.tier() == ActionTier.T2)
                .map(tool -> tool.name()))
                .containsExactlyInAnyOrder("send_email", "finalize_change_order");
    }

    @Test
    void t2HandlerCannotRunWithoutServerApproval() throws Exception {
        var handler = mock(com.scopepilot.backend.services.impl.AgentToolHandler.class);
        var t2Tool = new FunctionalAgentTool("send_email", ActionTier.T2, handler);
        var toolSet = mock(AgentToolSet.class);
        org.mockito.Mockito.when(toolSet.tools()).thenReturn(List.of(t2Tool));
        var registry = new AgentToolRegistry(toolSet, new DenyByDefaultApprovalGate());
        var context = new AgentToolContext(UUID.randomUUID(), 7L,
                new AgentRunStartRequest("Test", null, null, null));

        assertThatThrownBy(() -> registry.execute("send_email", context, Map.of("body", "hi")))
                .isInstanceOf(ApprovalRequiredException.class);
        verify(handler, never()).execute(context, Map.of("body", "hi"));
    }
}
