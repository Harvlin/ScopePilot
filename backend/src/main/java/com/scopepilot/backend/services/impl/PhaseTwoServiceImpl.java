package com.scopepilot.backend.services.impl;

import com.scopepilot.backend.domain.dto.AgreementClarificationResponse;
import com.scopepilot.backend.domain.dto.AgreementIngestionRequest;
import com.scopepilot.backend.domain.dto.AgreementIngestionResponse;
import com.scopepilot.backend.domain.dto.AgreementItemResolutionRequest;
import com.scopepilot.backend.domain.dto.AgreementItemResponse;
import com.scopepilot.backend.domain.dto.AgreementItemUpdateRequest;
import com.scopepilot.backend.domain.dto.ChatImportRequest;
import com.scopepilot.backend.domain.dto.ChatImportResponse;
import com.scopepilot.backend.domain.dto.MessageResponse;
import com.scopepilot.backend.domain.dto.PaymentMilestoneResponse;
import com.scopepilot.backend.domain.dto.PaymentMilestoneStatusRequest;
import com.scopepilot.backend.domain.entities.AgreementItem;
import com.scopepilot.backend.domain.entities.Message;
import com.scopepilot.backend.domain.entities.PaymentMilestone;
import com.scopepilot.backend.domain.entities.Project;
import com.scopepilot.backend.domain.enums.AgreementItemType;
import com.scopepilot.backend.domain.enums.ConfirmationStatus;
import com.scopepilot.backend.domain.enums.PaymentStatus;
import com.scopepilot.backend.exceptions.InvalidRequestException;
import com.scopepilot.backend.exceptions.ResourceNotFoundException;
import com.scopepilot.backend.mappers.AgreementItemMapper;
import com.scopepilot.backend.mappers.MessageMapper;
import com.scopepilot.backend.mappers.PaymentMilestoneMapper;
import com.scopepilot.backend.repositories.AgreementItemRepository;
import com.scopepilot.backend.repositories.MessageRepository;
import com.scopepilot.backend.repositories.PaymentMilestoneRepository;
import com.scopepilot.backend.repositories.ProjectRepository;
import com.scopepilot.backend.services.PhaseTwoService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PhaseTwoServiceImpl implements PhaseTwoService {

    private final ProjectRepository projectRepository;
    private final AgreementItemRepository agreementItemRepository;
    private final PaymentMilestoneRepository paymentMilestoneRepository;
    private final MessageRepository messageRepository;
    private final AgreementItemMapper agreementItemMapper;
    private final PaymentMilestoneMapper paymentMilestoneMapper;
    private final MessageMapper messageMapper;
    private final ChatExportParser chatExportParser;

    @Override
    @Transactional(readOnly = true)
    public AgreementIngestionResponse ingestAgreement(Long projectId, AgreementIngestionRequest request) {
        requireProject(projectId);
        return new AgreementIngestionResponse(
                projectId,
                request.sourceName().trim(),
                "RECEIVED",
                request.documentText().length(),
                "Text accepted. Agreement extraction is a stub; review and add extracted items before confirmation.");
    }

    @Override
    @Transactional(readOnly = true)
    public List<AgreementItemResponse> getAgreementItems(Long projectId) {
        requireProject(projectId);
        return agreementItemMapper.toResponses(agreementItemRepository.findByProjectIdOrderByIdAsc(projectId));
    }

    @Override
    @Transactional
    public AgreementItemResponse updateAgreementItem(
            Long projectId, Long itemId, AgreementItemUpdateRequest request) {
        requireProject(projectId);
        AgreementItem item = agreementItemRepository.findByIdAndProjectId(itemId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Agreement item not found: " + itemId));
        if (request.type() != AgreementItemType.REVISION_LIMIT && request.revisionsUsed() != null) {
            throw new InvalidRequestException("revisionsUsed can only be set on a revision limit item");
        }
        if (item.getConfirmationStatus() == ConfirmationStatus.AMBIGUOUS
                && request.confirmationStatus() == ConfirmationStatus.CONFIRMED) {
            throw new InvalidRequestException("Resolve an ambiguous agreement item through its clarification first");
        }

        item.setType(request.type());
        item.setValue(request.value().trim());
        item.setSourceQuote(request.sourceQuote().trim());
        item.setPage(request.page());
        item.setConfirmationStatus(request.confirmationStatus());
        item.setRevisionsUsed(request.revisionsUsed());
        return agreementItemMapper.toResponse(agreementItemRepository.save(item));
    }

    @Override
    @Transactional(readOnly = true)
    public List<AgreementClarificationResponse> getAgreementClarifications(Long projectId) {
        requireProject(projectId);
        return agreementItemRepository.findByProjectIdAndConfirmationStatusOrderByIdAsc(
                        projectId, ConfirmationStatus.AMBIGUOUS)
                .stream()
                .map(item -> new AgreementClarificationResponse(
                        item.getId(),
                        item.getType(),
                        item.getValue(),
                        item.getSourceQuote(),
                        item.getPage(),
                        clarificationQuestion(item)))
                .toList();
    }

    @Override
    @Transactional
    public AgreementItemResponse resolveAgreementClarification(
            Long projectId, Long itemId, AgreementItemResolutionRequest request) {
        requireProject(projectId);
        AgreementItem item = agreementItemRepository.findByIdAndProjectId(itemId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Agreement item not found: " + itemId));
        if (item.getConfirmationStatus() != ConfirmationStatus.AMBIGUOUS) {
            throw new InvalidRequestException("Only ambiguous agreement items can be resolved");
        }
        item.setValue(request.answer().trim());
        item.setConfirmationStatus(ConfirmationStatus.CONFIRMED);
        return agreementItemMapper.toResponse(agreementItemRepository.save(item));
    }

    @Override
    @Transactional
    public PaymentMilestoneResponse updateMilestoneStatus(
            Long projectId, Long milestoneId, PaymentMilestoneStatusRequest request) {
        requireProject(projectId);
        PaymentMilestone milestone = paymentMilestoneRepository.findByIdAndProjectId(milestoneId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment milestone not found: " + milestoneId));
        milestone.setStatus(request.status());
        if (request.dueDate() != null) {
            milestone.setDueDate(request.dueDate());
        }
        if (request.status() == PaymentStatus.PAID) {
            if (milestone.getPaidDate() == null) {
                milestone.setPaidDate(LocalDate.now());
            }
        } else {
            milestone.setPaidDate(null);
        }
        return paymentMilestoneMapper.toResponse(paymentMilestoneRepository.save(milestone));
    }

    @Override
    @Transactional
    public ChatImportResponse importChat(Long projectId, ChatImportRequest request) {
        Project project = requireProject(projectId);
        ChatExportParser.ParseResult parsed = chatExportParser.parse(
                request.format(), request.freelancerName(), request.text(), request.dateOrder());
        java.util.Set<String> seenHashes = new java.util.HashSet<>();
        List<Message> inserted = parsed.messages().stream()
                .map(parsedMessage -> {
                    String dedupHash = ChatExportParser.dedupHash(
                            parsedMessage.sentAt(), parsedMessage.sender(), parsedMessage.content());
                    if (!seenHashes.add(dedupHash)
                            || messageRepository.existsByProjectIdAndDedupHash(projectId, dedupHash)) {
                        return null;
                    }
                    return messageRepository.save(Message.builder()
                            .project(project)
                            .sentAt(parsedMessage.sentAt())
                            .sender(parsedMessage.sender())
                            .content(parsedMessage.content())
                            .sourceId(request.sourceId())
                            .dedupHash(dedupHash)
                            .build());
                })
                .filter(message -> message != null)
                .toList();
        int parsedCount = parsed.messages().size();
        List<MessageResponse> insertedResponses = messageMapper.toResponses(inserted);
        return new ChatImportResponse(
                projectId,
                parsedCount,
                inserted.size(),
                parsedCount - inserted.size(),
                parsed.skippedLines(),
                insertedResponses);
    }

    @Override
    @Transactional
    public void deleteProject(Long projectId) {
        Project project = requireProject(projectId);
        projectRepository.delete(project);
    }

    private Project requireProject(Long projectId) {
        return projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));
    }

    private String clarificationQuestion(AgreementItem item) {
        if (item.getType() == AgreementItemType.REVISION_LIMIT) {
            return "How many revisions are included? The clause is ambiguous: " + item.getSourceQuote();
        }
        return "What value should be used for this agreement term? The clause is ambiguous: "
                + item.getSourceQuote();
    }
}
