package com.scopepilot.backend.services.impl;

import com.scopepilot.backend.domain.entities.Action;
import com.scopepilot.backend.domain.entities.Finding;
import com.scopepilot.backend.domain.enums.ActionStatus;
import com.scopepilot.backend.domain.enums.ActionTier;
import com.scopepilot.backend.domain.enums.ActionType;
import com.scopepilot.backend.domain.enums.FindingStatus;
import com.scopepilot.backend.domain.enums.FindingType;
import com.scopepilot.backend.domain.enums.MessageTone;
import com.scopepilot.backend.domain.enums.ResolvedStrategy;
import com.scopepilot.backend.repositories.ActionRepository;
import com.scopepilot.backend.repositories.FindingRepository;
import com.scopepilot.backend.validators.DraftMessageGuardrail;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

@Component
public class ActionPackPersister {

    private final FindingRepository findingRepository;
    private final ActionRepository actionRepository;
    private final StrategyDraftComposer strategyDraftComposer;
    private final DraftMessageGuardrail draftMessageGuardrail;

    public ActionPackPersister(
            FindingRepository findingRepository,
            ActionRepository actionRepository,
            StrategyDraftComposer strategyDraftComposer,
            DraftMessageGuardrail draftMessageGuardrail) {
        this.findingRepository = findingRepository;
        this.actionRepository = actionRepository;
        this.strategyDraftComposer = strategyDraftComposer;
        this.draftMessageGuardrail = draftMessageGuardrail;
    }

    @Transactional(readOnly = true)
    public List<Finding> actionableFindings(Long projectId) {
        return findingRepository.findByProjectIdOrderByIdAsc(projectId).stream()
                .filter(finding -> finding.getStatus() != FindingStatus.RESOLVED
                        && finding.getStatus() != FindingStatus.DISMISSED
                        && finding.getType() != FindingType.AMBIGUOUS)
                .toList();
    }

    @Transactional
    public List<Action> persistMissingActionsForProject(
            Long projectId,
            MessageTone preferredTone,
            ResolvedStrategy fallbackStrategy) {
        List<Finding> findings = actionableFindings(projectId);
        List<Action> created = new ArrayList<>();
        MessageTone tone = preferredTone == null ? MessageTone.NEUTRAL : preferredTone;

        for (Finding finding : findings) {
            Set<ActionType> existingTypes = EnumSet.noneOf(ActionType.class);
            for (Action existing : actionRepository.findByFindingIdOrderByIdAsc(finding.getId())) {
                existingTypes.add(existing.getType());
            }

            ResolvedStrategy effectiveStrategy = finding.getResolvedStrategy() != null
                    ? finding.getResolvedStrategy()
                    : fallbackStrategy;

            for (ActionType actionType : desiredActionTypes(finding.getType(), effectiveStrategy)) {
                if (existingTypes.contains(actionType)) {
                    continue;
                }
                String draft = strategyDraftComposer.compose(finding, actionType, effectiveStrategy, tone);
                draftMessageGuardrail.validate(draft);
                Action saved = actionRepository.save(Action.builder()
                        .finding(finding)
                        .type(actionType)
                        .tier(tierFor(actionType))
                        .status(ActionStatus.DRAFT)
                        .draftContent(draft)
                        .payloadHash(PayloadHashCalculator.sha256(draft))
                        .build());
                created.add(saved);
                existingTypes.add(actionType);
            }
        }
        return created;
    }

    private List<ActionType> desiredActionTypes(FindingType findingType, ResolvedStrategy strategy) {
        return switch (findingType) {
            case OUT_OF_SCOPE, REVISION_OVERAGE, DEADLINE_SHIFT -> List.of(
                    ActionType.DRAFT_CHANGE_ORDER,
                    ActionType.FINALIZE_CHANGE_ORDER,
                    ActionType.DRAFT_MESSAGE,
                    ActionType.SEND_EMAIL,
                    ActionType.SCHEDULE_REMINDER);
            case LATE_PAYMENT -> List.of(
                    ActionType.DRAFT_MESSAGE,
                    ActionType.SCHEDULE_REMINDER,
                    ActionType.SEND_EMAIL);
            case IMPLICIT_COMMITMENT -> {
                if (strategy == ResolvedStrategy.ABSORB_AND_LOG) {
                    yield List.of(ActionType.UPDATE_LEDGER, ActionType.DRAFT_MESSAGE);
                }
                if (strategy == ResolvedStrategy.LIGHTLY_NEGOTIATE) {
                    yield List.of(ActionType.DRAFT_MESSAGE, ActionType.SEND_EMAIL);
                }
                yield List.of(
                        ActionType.DRAFT_CHANGE_ORDER,
                        ActionType.DRAFT_MESSAGE,
                        ActionType.FINALIZE_CHANGE_ORDER,
                        ActionType.SEND_EMAIL);
            }
            case AMBIGUOUS -> List.of();
        };
    }

    private static ActionTier tierFor(ActionType type) {
        return switch (type) {
            case SEND_EMAIL, FINALIZE_CHANGE_ORDER -> ActionTier.T2;
            case UPDATE_LEDGER, DRAFT_CHANGE_ORDER, DRAFT_MESSAGE, SCHEDULE_REMINDER -> ActionTier.T1;
        };
    }
}
