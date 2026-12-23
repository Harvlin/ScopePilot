package com.scopepilot.backend.services.impl;

import com.scopepilot.backend.domain.entities.Action;
import com.scopepilot.backend.domain.enums.ActionStatus;
import com.scopepilot.backend.domain.enums.ActionTier;
import com.scopepilot.backend.exceptions.ApprovalRequiredException;
import com.scopepilot.backend.exceptions.InvalidRequestException;
import com.scopepilot.backend.exceptions.ResourceNotFoundException;
import com.scopepilot.backend.repositories.ActionRepository;
import com.scopepilot.backend.services.ApprovalTokenService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.UUID;

@Service
public class ApprovalTokenServiceImpl implements ApprovalTokenService {

    private final ActionRepository actionRepository;
    private final Clock clock;
    private final long tokenTtlMinutes;

    @Autowired
    public ApprovalTokenServiceImpl(
            ActionRepository actionRepository,
            @Value("${scopepilot.approval.token-ttl-minutes:10}") long tokenTtlMinutes) {
        this(actionRepository, Clock.systemDefaultZone(), tokenTtlMinutes);
    }

    public ApprovalTokenServiceImpl(ActionRepository actionRepository) {
        this(actionRepository, Clock.systemDefaultZone(), 10L);
    }

    public ApprovalTokenServiceImpl(ActionRepository actionRepository, Clock clock) {
        this(actionRepository, clock, 10L);
    }

    public ApprovalTokenServiceImpl(ActionRepository actionRepository, Clock clock, long tokenTtlMinutes) {
        if (tokenTtlMinutes <= 0) {
            throw new IllegalArgumentException("scopepilot.approval.token-ttl-minutes must be positive");
        }
        this.actionRepository = actionRepository;
        this.clock = clock;
        this.tokenTtlMinutes = tokenTtlMinutes;
    }

    @Override
    @Transactional
    public Action approveAndMint(Long actionId) {
        Action action = actionRepository.findWithLockById(actionId)
                .orElseThrow(() -> new ResourceNotFoundException("Action not found: " + actionId));
        if (action.getStatus() == ActionStatus.EXECUTED) {
            throw new InvalidRequestException("Executed actions cannot be re-approved");
        }
        if (action.getStatus() == ActionStatus.REJECTED) {
            throw new InvalidRequestException("Rejected actions cannot be approved");
        }

        LocalDateTime now = LocalDateTime.now(clock);
        String payloadHash = PayloadHashCalculator.sha256(action.getDraftContent());
        action.setPayloadHash(payloadHash);
        action.setStatus(ActionStatus.APPROVED);
        action.setApprovedAt(now);

        if (action.getTier() == ActionTier.T2) {
            action.setApprovalTokenId(UUID.randomUUID().toString());
            action.setTokenExpiresAt(now.plusMinutes(tokenTtlMinutes));
        } else {
            action.setApprovalTokenId(null);
            action.setTokenExpiresAt(null);
        }
        return actionRepository.saveAndFlush(action);
    }

    @Override
    @Transactional
    public Action invalidateOnDraftEdit(Action action, String updatedDraftContent) {
        if (action.getStatus() == ActionStatus.EXECUTED) {
            throw new InvalidRequestException("Executed actions cannot be edited");
        }
        action.setDraftContent(updatedDraftContent);
        action.setPayloadHash(PayloadHashCalculator.sha256(updatedDraftContent));
        // Any draft mutation after approval revokes the payload-bound T2 token and forces re-approval.
        if (action.getStatus() == ActionStatus.APPROVED || action.getApprovalTokenId() != null) {
            action.setStatus(ActionStatus.DRAFT);
            action.setApprovalTokenId(null);
            action.setTokenExpiresAt(null);
            action.setApprovedAt(null);
        }
        return actionRepository.saveAndFlush(action);
    }

    @Override
    // Commit token revocation in its own transaction so downstream execution failures cannot restore a spent token.
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Action verifyAndConsumeT2(Long actionId, String approvalToken, String expectedPayloadHash) {
        Action action = actionRepository.findWithLockById(actionId)
                .orElseThrow(() -> new ResourceNotFoundException("Action not found: " + actionId));
        if (action.getTier() != ActionTier.T2) {
            throw new InvalidRequestException("Action " + actionId + " is not a T2 action");
        }
        if (action.getStatus() != ActionStatus.APPROVED) {
            throw new ApprovalRequiredException("T2 action must be in APPROVED state before execution");
        }
        if (approvalToken == null || approvalToken.isBlank() || action.getApprovalTokenId() == null) {
            throw new ApprovalRequiredException("A valid server-issued T2 approval token is required");
        }
        if (!constantTimeEquals(action.getApprovalTokenId(), approvalToken.trim())) {
            throw new ApprovalRequiredException("Invalid T2 approval token");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        if (action.getTokenExpiresAt() == null || now.isAfter(action.getTokenExpiresAt())) {
            action.setApprovalTokenId(null);
            action.setTokenExpiresAt(null);
            action.setStatus(ActionStatus.DRAFT);
            action.setApprovedAt(null);
            actionRepository.saveAndFlush(action);
            throw new ApprovalRequiredException("T2 approval token has expired; re-approval required");
        }

        String currentHash = PayloadHashCalculator.sha256(action.getDraftContent());
        if (action.getPayloadHash() == null || !constantTimeEquals(action.getPayloadHash(), currentHash)) {
            throw new ApprovalRequiredException("Action draft payload hash mismatch; re-approval required");
        }
        if (expectedPayloadHash != null && !expectedPayloadHash.isBlank()
                && !constantTimeEquals(currentHash, expectedPayloadHash.trim())) {
            throw new ApprovalRequiredException("Presented payloadHash does not match approved draft");
        }

        action.setApprovalTokenId(null);
        action.setTokenExpiresAt(null);
        return actionRepository.saveAndFlush(action);
    }

    private boolean constantTimeEquals(String expected, String actual) {
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                actual.getBytes(StandardCharsets.UTF_8));
    }
}
