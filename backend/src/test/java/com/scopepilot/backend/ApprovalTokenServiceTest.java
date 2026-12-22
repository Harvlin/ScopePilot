package com.scopepilot.backend;

import com.scopepilot.backend.domain.dto.AgentRunStartRequest;
import com.scopepilot.backend.domain.entities.Action;
import com.scopepilot.backend.domain.entities.Finding;
import com.scopepilot.backend.domain.entities.Project;
import com.scopepilot.backend.domain.enums.ActionStatus;
import com.scopepilot.backend.domain.enums.ActionTier;
import com.scopepilot.backend.domain.enums.ActionType;
import com.scopepilot.backend.exceptions.ApprovalRequiredException;
import com.scopepilot.backend.repositories.ActionRepository;
import com.scopepilot.backend.services.impl.AgentToolContext;
import com.scopepilot.backend.services.impl.ApprovalTokenServiceImpl;
import com.scopepilot.backend.services.impl.PayloadHashCalculator;
import com.scopepilot.backend.services.impl.PhaseFourApprovalGate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ApprovalTokenServiceTest {

    private static final Instant BASE_INSTANT = Instant.parse("2026-12-22T14:00:00Z");
    private static final ZoneId ZONE = ZoneId.of("UTC");

    private ActionRepository actionRepository;
    private MutableClock clock;
    private ApprovalTokenServiceImpl service;
    private Action t2Action;

    @BeforeEach
    void setUp() {
        actionRepository = mock(ActionRepository.class);
        clock = new MutableClock(BASE_INSTANT, ZONE);
        service = new ApprovalTokenServiceImpl(actionRepository, clock);

        Project project = Project.builder().id(1L).name("Coffee Shop").clientName("Toko Kopi").build();
        Finding finding = Finding.builder().id(10L).project(project).build();
        t2Action = Action.builder()
                .id(42L)
                .finding(finding)
                .type(ActionType.SEND_EMAIL)
                .tier(ActionTier.T2)
                .status(ActionStatus.DRAFT)
                .draftContent("Hi Toko Kopi, attached is the change order.")
                .payloadHash(PayloadHashCalculator.sha256("Hi Toko Kopi, attached is the change order."))
                .build();

        when(actionRepository.findWithLockById(42L)).thenReturn(Optional.of(t2Action));
        when(actionRepository.saveAndFlush(any(Action.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void mintsTenMinutePayloadBoundTokenAndRejectsReplay() {
        Action approved = service.approveAndMint(42L);
        String token = approved.getApprovalTokenId();

        assertThat(approved.getStatus()).isEqualTo(ActionStatus.APPROVED);
        assertThat(token).isNotBlank();
        assertThat(approved.getPayloadHash())
                .isEqualTo(PayloadHashCalculator.sha256("Hi Toko Kopi, attached is the change order."));
        assertThat(approved.getTokenExpiresAt())
                .isEqualTo(approved.getApprovedAt().plusMinutes(10));

        Action consumed = service.verifyAndConsumeT2(42L, token, approved.getPayloadHash());
        assertThat(consumed.getApprovalTokenId()).isNull();
        assertThat(consumed.getTokenExpiresAt()).isNull();

        assertThatThrownBy(() -> service.verifyAndConsumeT2(42L, token, approved.getPayloadHash()))
                .isInstanceOf(ApprovalRequiredException.class)
                .hasMessageContaining("token");
    }

    @Test
    void editingDraftAfterApprovalInvalidatesPriorTokenAndRequiresReapproval() {
        Action approved = service.approveAndMint(42L);
        String priorToken = approved.getApprovalTokenId();
        String priorHash = approved.getPayloadHash();

        Action edited = service.invalidateOnDraftEdit(approved, "Updated draft with discount.");
        assertThat(edited.getStatus()).isEqualTo(ActionStatus.DRAFT);
        assertThat(edited.getApprovalTokenId()).isNull();
        assertThat(edited.getTokenExpiresAt()).isNull();
        assertThat(edited.getApprovedAt()).isNull();
        assertThat(edited.getPayloadHash()).isNotEqualTo(priorHash);

        assertThatThrownBy(() -> service.verifyAndConsumeT2(42L, priorToken, priorHash))
                .isInstanceOf(ApprovalRequiredException.class)
                .hasMessageContaining("APPROVED");
    }

    @Test
    void rejectsExpiredToken() {
        Action approved = service.approveAndMint(42L);
        String token = approved.getApprovalTokenId();

        clock.advanceSeconds(601);

        assertThatThrownBy(() -> service.verifyAndConsumeT2(42L, token, approved.getPayloadHash()))
                .isInstanceOf(ApprovalRequiredException.class)
                .hasMessageContaining("expired");
        assertThat(t2Action.getStatus()).isEqualTo(ActionStatus.DRAFT);
        assertThat(t2Action.getApprovalTokenId()).isNull();
    }

    @Test
    void rejectsHashMismatchWhenPayloadTamperedOrExpectedHashDiffers() {
        Action approved = service.approveAndMint(42L);
        String token = approved.getApprovalTokenId();

        assertThatThrownBy(() -> service.verifyAndConsumeT2(42L, token, "0".repeat(64)))
                .isInstanceOf(ApprovalRequiredException.class)
                .hasMessageContaining("payloadHash");

        t2Action.setDraftContent("Tampered content");
        assertThatThrownBy(() -> service.verifyAndConsumeT2(42L, token, null))
                .isInstanceOf(ApprovalRequiredException.class)
                .hasMessageContaining("hash mismatch");
    }

    @Test
    void phaseFourGateBlocksExecutionWithoutToken() {
        var gate = new PhaseFourApprovalGate(service);
        var context = new AgentToolContext(UUID.randomUUID(), 1L,
                new AgentRunStartRequest("Test", null, null, null));

        assertThatThrownBy(() -> gate.authorize(context, "send_email", Map.of("actionId", 42L)))
                .isInstanceOf(ApprovalRequiredException.class);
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
