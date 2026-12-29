package com.scopepilot.backend.services.impl;

import com.scopepilot.backend.domain.entities.Project;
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
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class ProjectCascadeDeleter {

    private final ApprovalTokenRepository approvalTokenRepository;
    private final ActionRepository actionRepository;
    private final FindingRepository findingRepository;
    private final TraceStepRepository traceStepRepository;
    private final AgentRunRepository agentRunRepository;
    private final MessageRepository messageRepository;
    private final AgreementItemRepository agreementItemRepository;
    private final PaymentMilestoneRepository paymentMilestoneRepository;
    private final RateCardItemRepository rateCardItemRepository;
    private final ReminderRepository reminderRepository;
    private final ProjectRepository projectRepository;

    @Transactional
    public void deleteProjectAndChildren(Project project) {
        Long projectId = project.getId();
        // Delete bottom-up in FK order so MySQL 8.4 and non-cascading contexts both stay clean.
        approvalTokenRepository.deleteByProjectId(projectId);
        actionRepository.deleteByProjectId(projectId);
        findingRepository.deleteByProjectId(projectId);
        traceStepRepository.deleteByProjectId(projectId);
        agentRunRepository.deleteByProjectId(projectId);
        messageRepository.deleteByProjectId(projectId);
        agreementItemRepository.deleteByProjectId(projectId);
        paymentMilestoneRepository.deleteByProjectId(projectId);
        rateCardItemRepository.deleteByProjectId(projectId);
        reminderRepository.deleteByProjectId(projectId);
        projectRepository.deleteById(projectId);
        projectRepository.flush();
    }
}
