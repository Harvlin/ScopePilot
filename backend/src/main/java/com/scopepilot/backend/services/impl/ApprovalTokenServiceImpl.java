package com.scopepilot.backend.services.impl;

import com.scopepilot.backend.domain.entities.Action;
import com.scopepilot.backend.domain.entities.ApprovalToken;
import com.scopepilot.backend.domain.enums.ActionStatus;
import com.scopepilot.backend.domain.enums.ActionTier;
import com.scopepilot.backend.exceptions.ApprovalRequiredException;
import com.scopepilot.backend.exceptions.InvalidRequestException;
import com.scopepilot.backend.exceptions.ResourceNotFoundException;
import com.scopepilot.backend.repositories.ActionRepository;
import com.scopepilot.backend.repositories.ApprovalTokenRepository;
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
import java.util.List;
import java.util.UUID;

@Service
public class ApprovalTokenServiceImpl implements ApprovalTokenService {

    private final ActionRepository actionRepository;
    private final ApprovalTokenRepository approvalTokenRepository;
    private final Clock clock;
    private final long tokenTtlMinutes;

    @Autowired
    public ApprovalTokenServiceImpl(
            ActionRepository actionRepository,
            ApprovalTokenRepository approvalTokenRepository,
            @Value("${scopepilot.approval.token-ttl-minutes:10}") long tokenTtlMinutes) {
        this(actionRepository, approvalTokenRepository, Clock.systemDefaultZone(), tokenTtlMinutes);
    }

    public ApprovalTokenServiceImpl(ActionRepository actionRepository) {
        this(actionRepository, null, Clock.systemDefaultZone(), 10L);
    }

    public ApprovalTokenServiceImpl(ActionRepository actionRepository, Clock clock) {
        this(actionRepository, null, clock, 10L);
    }

    public ApprovalTokenServiceImpl(
            ActionRepository actionRepository,
            ApprovalTokenRepository approvalTokenRepository,
            Clock clock,
            long tokenTtlMinutes) {
        if (tokenTtlMinutes <= 0) {
            throw new IllegalArgumentException("scopepilot.approval.token-ttl-minutes must be positive");
        }
        this.actionRepository = actionRepository;
        this.approvalTokenRepository = approvalTokenRepository;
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
        action.setErrorMessage(null);

        if (action.getTier() == ActionTier.T2) {
            revokeUnusedTokens(action.getId(), now);
            String rawToken = UUID.randomUUID().toString();
            LocalDateTime expiresAt = now.plusMinutes(tokenTtlMinutes);
            action.setApprovalTokenId(rawToken);
            action.setTokenExpiresAt(expiresAt);
            Action saved = actionRepository.saveAndFlush(action);
            if (approvalTokenRepository != null) {
                approvalTokenRepository.saveAndFlush(ApprovalToken.builder()
                        .action(saved)
                        .tokenHash(PayloadHashCalculator.sha256(rawToken))
                        .contentHash(payloadHash)
                        .issuedAt(now)
                        .expiresAt(expiresAt)
                        .used(false)
                        .build());
            }
            return saved;
        } else {
            action.setApprovalTokenId(null);
            action.setTokenExpiresAt(null);
            return actionRepository.saveAndFlush(action);
        }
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
            revokeUnusedTokens(action.getId(), LocalDateTime.now(clock));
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
        if (approvalToken == null || approvalToken.isBlank()) {
            throw new ApprovalRequiredException("A valid server-issued T2 approval token is required");
        }

        LocalDateTime now = LocalDateTime.now(clock);
        String currentHash = PayloadHashCalculator.sha256(action.getDraftContent());
        if (approvalTokenRepository != null) {
            String presentedTokenHash = PayloadHashCalculator.sha256(approvalToken.trim());
            ApprovalToken tokenRow = approvalTokenRepository.findByActionIdAndTokenHash(actionId, presentedTokenHash)
                    .orElseThrow(() -> new ApprovalRequiredException("Invalid T2 approval token"));
            if (tokenRow.isUsed()) {
                throw new ApprovalRequiredException("T2 approval token has already been used");
            }
            if (now.isAfter(tokenRow.getExpiresAt())) {
                expireActionAndTokens(action, tokenRow, now);
                throw new ApprovalRequiredException("T2 approval token has expired; re-approval required");
            }
            if (action.getPayloadHash() == null
                    || !constantTimeEquals(tokenRow.getContentHash(), currentHash)
                    || !constantTimeEquals(action.getPayloadHash(), currentHash)) {
                throw new ApprovalRequiredException("Action draft payload hash mismatch; re-approval required");
            }
            if (expectedPayloadHash != null && !expectedPayloadHash.isBlank()
                    && !constantTimeEquals(currentHash, expectedPayloadHash.trim())) {
                throw new ApprovalRequiredException("Presented payloadHash does not match approved draft");
            }
            tokenRow.setUsed(true);
            tokenRow.setUsedAt(now);
            approvalTokenRepository.saveAndFlush(tokenRow);
        } else {
            if (action.getApprovalTokenId() == null) {
                throw new ApprovalRequiredException("A valid server-issued T2 approval token is required");
            }
            if (!constantTimeEquals(action.getApprovalTokenId(), approvalToken.trim())) {
                throw new ApprovalRequiredException("Invalid T2 approval token");
            }
            if (action.getTokenExpiresAt() == null || now.isAfter(action.getTokenExpiresAt())) {
                expireActionAndTokens(action, null, now);
                throw new ApprovalRequiredException("T2 approval token has expired; re-approval required");
            }
            if (action.getPayloadHash() == null || !constantTimeEquals(action.getPayloadHash(), currentHash)) {
                throw new ApprovalRequiredException("Action draft payload hash mismatch; re-approval required");
            }
            if (expectedPayloadHash != null && !expectedPayloadHash.isBlank()
                    && !constantTimeEquals(currentHash, expectedPayloadHash.trim())) {
                throw new ApprovalRequiredException("Presented payloadHash does not match approved draft");
            }
        }

        action.setApprovalTokenId(null);
        action.setTokenExpiresAt(null);
        return actionRepository.saveAndFlush(action);
    }

    private void revokeUnusedTokens(Long actionId, LocalDateTime now) {
        if (approvalTokenRepository == null || actionId == null) {
            return;
        }
        List<ApprovalToken> unused = approvalTokenRepository.findByActionIdAndUsedFalse(actionId);
        for (ApprovalToken token : unused) {
            token.setUsed(true);
            token.setUsedAt(now);
        }
        if (!unused.isEmpty()) {
            approvalTokenRepository.saveAllAndFlush(unused);
        }
    }

    private void expireActionAndTokens(Action action, ApprovalToken tokenRow, LocalDateTime now) {
        if (tokenRow != null && approvalTokenRepository != null) {
            tokenRow.setUsed(true);
            tokenRow.setUsedAt(now);
            approvalTokenRepository.saveAndFlush(tokenRow);
        }
        action.setApprovalTokenId(null);
        action.setTokenExpiresAt(null);
        action.setStatus(ActionStatus.DRAFT);
        action.setApprovedAt(null);
        actionRepository.saveAndFlush(action);
    }

    private boolean constantTimeEquals(String expected, String actual) {
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                actual.getBytes(StandardCharsets.UTF_8));
    }
}
