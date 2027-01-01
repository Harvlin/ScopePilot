package com.scopepilot.backend.services.impl;

import com.scopepilot.backend.domain.dto.AgreementClarificationResponse;
import com.scopepilot.backend.domain.dto.AgreementIngestionRequest;
import com.scopepilot.backend.domain.dto.AgreementIngestionResponse;
import com.scopepilot.backend.domain.dto.AgreementItemCreateRequest;
import com.scopepilot.backend.domain.dto.AgreementItemResolutionRequest;
import com.scopepilot.backend.domain.dto.AgreementItemResponse;
import com.scopepilot.backend.domain.dto.AgreementItemUpdateRequest;
import com.scopepilot.backend.domain.dto.AuditDisclaimer;
import com.scopepilot.backend.domain.dto.ChatImportRequest;
import com.scopepilot.backend.domain.dto.ChatImportResponse;
import com.scopepilot.backend.domain.dto.EffortCatalogItemRequest;
import com.scopepilot.backend.domain.dto.EffortCatalogItemResponse;
import com.scopepilot.backend.domain.dto.MessageResponse;
import com.scopepilot.backend.domain.dto.PaymentMilestoneResponse;
import com.scopepilot.backend.domain.dto.PaymentMilestoneStatusRequest;
import com.scopepilot.backend.domain.dto.ProjectCreateRequest;
import com.scopepilot.backend.domain.dto.ProjectResponse;
import com.scopepilot.backend.domain.dto.ReminderResponse;
import com.scopepilot.backend.domain.entities.AgreementItem;
import com.scopepilot.backend.domain.entities.Message;
import com.scopepilot.backend.domain.entities.PaymentMilestone;
import com.scopepilot.backend.domain.entities.Project;
import com.scopepilot.backend.domain.entities.RateCardItem;
import com.scopepilot.backend.domain.enums.AgreementItemType;
import com.scopepilot.backend.domain.enums.ConfirmationStatus;
import com.scopepilot.backend.domain.enums.PaymentStatus;
import com.scopepilot.backend.domain.enums.ProjectStatus;
import com.scopepilot.backend.exceptions.InvalidRequestException;
import com.scopepilot.backend.exceptions.ResourceNotFoundException;
import com.scopepilot.backend.mappers.AgreementItemMapper;
import com.scopepilot.backend.mappers.MessageMapper;
import com.scopepilot.backend.mappers.PaymentMilestoneMapper;
import com.scopepilot.backend.mappers.ProjectMapper;
import com.scopepilot.backend.mappers.RateCardItemMapper;
import com.scopepilot.backend.mappers.ReminderMapper;
import com.scopepilot.backend.repositories.AgreementItemRepository;
import com.scopepilot.backend.repositories.MessageRepository;
import com.scopepilot.backend.repositories.PaymentMilestoneRepository;
import com.scopepilot.backend.repositories.ProjectRepository;
import com.scopepilot.backend.repositories.RateCardItemRepository;
import com.scopepilot.backend.repositories.ReminderRepository;
import com.scopepilot.backend.services.ProjectIngestionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Service
public class ProjectIngestionServiceImpl implements ProjectIngestionService {

    private final ProjectRepository projectRepository;
    private final AgreementItemRepository agreementItemRepository;
    private final PaymentMilestoneRepository paymentMilestoneRepository;
    private final MessageRepository messageRepository;
    private final RateCardItemRepository rateCardItemRepository;
    private final ReminderRepository reminderRepository;
    private final ProjectMapper projectMapper;
    private final AgreementItemMapper agreementItemMapper;
    private final PaymentMilestoneMapper paymentMilestoneMapper;
    private final MessageMapper messageMapper;
    private final RateCardItemMapper rateCardItemMapper;
    private final ReminderMapper reminderMapper;
    private final ChatExportParser chatExportParser;
    private final PdfTextExtractor pdfTextExtractor;
    private final AgreementExtractor agreementExtractor;
    private final ProjectCascadeDeleter projectCascadeDeleter;

    @Autowired
    public ProjectIngestionServiceImpl(
            ProjectRepository projectRepository,
            AgreementItemRepository agreementItemRepository,
            PaymentMilestoneRepository paymentMilestoneRepository,
            MessageRepository messageRepository,
            RateCardItemRepository rateCardItemRepository,
            ReminderRepository reminderRepository,
            ProjectMapper projectMapper,
            AgreementItemMapper agreementItemMapper,
            PaymentMilestoneMapper paymentMilestoneMapper,
            MessageMapper messageMapper,
            RateCardItemMapper rateCardItemMapper,
            ReminderMapper reminderMapper,
            ChatExportParser chatExportParser,
            PdfTextExtractor pdfTextExtractor,
            AgreementExtractor agreementExtractor,
            ProjectCascadeDeleter projectCascadeDeleter) {
        this.projectRepository = projectRepository;
        this.agreementItemRepository = agreementItemRepository;
        this.paymentMilestoneRepository = paymentMilestoneRepository;
        this.messageRepository = messageRepository;
        this.rateCardItemRepository = rateCardItemRepository;
        this.reminderRepository = reminderRepository;
        this.projectMapper = projectMapper;
        this.agreementItemMapper = agreementItemMapper;
        this.paymentMilestoneMapper = paymentMilestoneMapper;
        this.messageMapper = messageMapper;
        this.rateCardItemMapper = rateCardItemMapper;
        this.reminderMapper = reminderMapper;
        this.chatExportParser = chatExportParser;
        this.pdfTextExtractor = pdfTextExtractor;
        this.agreementExtractor = agreementExtractor;
        this.projectCascadeDeleter = projectCascadeDeleter;
    }

    public ProjectIngestionServiceImpl(
            ProjectRepository projectRepository,
            AgreementItemRepository agreementItemRepository,
            PaymentMilestoneRepository paymentMilestoneRepository,
            MessageRepository messageRepository,
            AgreementItemMapper agreementItemMapper,
            PaymentMilestoneMapper paymentMilestoneMapper,
            MessageMapper messageMapper,
            ChatExportParser chatExportParser) {
        this(projectRepository, agreementItemRepository, paymentMilestoneRepository, messageRepository,
                null, null, null, agreementItemMapper, paymentMilestoneMapper, messageMapper,
                null, null, chatExportParser, new PdfTextExtractor(), new AgreementExtractor(), null);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProjectResponse> listProjects(String ownerKey) {
        return projectMapper.toResponses(projectRepository.findByOwnerKeyOrderByIdAsc(ownerKey));
    }

    @Override
    @Transactional(readOnly = true)
    public ProjectResponse getProject(Long projectId, String ownerKey) {
        return projectMapper.toResponse(requireProjectInWorkspace(projectId, ownerKey));
    }

    @Override
    @Transactional
    public ProjectResponse createProject(ProjectCreateRequest request, String ownerKey) {
        Project project = projectRepository.save(Project.builder()
                .ownerKey(ownerKey)
                .name(request.name().trim())
                .clientName(request.clientName().trim())
                .hourlyRate(request.hourlyRate())
                .status(ProjectStatus.ACTIVE)
                .demo(false)
                .build());
        if (rateCardItemRepository != null) {
            rateCardItemRepository.saveAll(List.of(
                    RateCardItem.builder().project(project).category("Revision")
                            .description("Minor UI revision").standardHours(new BigDecimal("2.00")).build(),
                    RateCardItem.builder().project(project).category("Landing page")
                            .description("Add 1 landing page section").standardHours(new BigDecimal("4.00")).build(),
                    RateCardItem.builder().project(project).category("Dashboard")
                            .description("Simple admin dashboard module").standardHours(new BigDecimal("12.00")).build()));
        }
        return projectMapper.toResponse(project);
    }

    @Override
    @Transactional
    public AgreementIngestionResponse ingestAgreement(Long projectId, AgreementIngestionRequest request) {
        Project project = requireProject(projectId);
        List<PdfTextExtractor.ExtractedPage> pages = List.of(
                new PdfTextExtractor.ExtractedPage(1, request.documentText()));
        List<AgreementItem> extracted = agreementExtractor.extractItems(project, pages);
        if (!extracted.isEmpty()) {
            extracted = agreementItemRepository.saveAll(extracted);
        }
        return new AgreementIngestionResponse(
                projectId,
                request.sourceName().trim(),
                "EXTRACTED",
                request.documentText().length(),
                1,
                "Text ingested and parsed. Confirm extracted items before they become the baseline.",
                agreementItemMapper.toResponses(extracted),
                AuditDisclaimer.ESTIMATE_ONLY);
    }

    @Override
    @Transactional
    public AgreementIngestionResponse ingestAgreementPdf(Long projectId, MultipartFile file) {
        Project project = requireProject(projectId);
        if (file == null || file.isEmpty()) {
            throw new InvalidRequestException("Uploaded PDF file must not be empty");
        }
        String filename = file.getOriginalFilename() == null || file.getOriginalFilename().isBlank()
                ? "contract.pdf"
                : file.getOriginalFilename();
        PdfTextExtractor.ExtractedDocument doc;
        try {
            doc = pdfTextExtractor.extract(file.getInputStream(), filename);
        } catch (IOException exception) {
            throw new InvalidRequestException("Could not read uploaded PDF file: " + exception.getMessage());
        }
        List<AgreementItem> extracted = agreementExtractor.extractItems(project, doc.pages());
        if (!extracted.isEmpty()) {
            extracted = agreementItemRepository.saveAll(extracted);
        }
        return new AgreementIngestionResponse(
                projectId,
                filename,
                "EXTRACTED",
                doc.combinedText().length(),
                doc.pageCount(),
                "PDF parsed across " + doc.pageCount() + " page(s). Confirm extracted items before baseline lock.",
                agreementItemMapper.toResponses(extracted),
                AuditDisclaimer.ESTIMATE_ONLY);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AgreementItemResponse> getAgreementItems(Long projectId) {
        requireProject(projectId);
        return agreementItemMapper.toResponses(agreementItemRepository.findByProjectIdOrderByIdAsc(projectId));
    }

    @Override
    @Transactional
    public AgreementItemResponse createAgreementItem(Long projectId, AgreementItemCreateRequest request) {
        Project project = requireProject(projectId);
        if (request.type() != AgreementItemType.REVISION_LIMIT && request.revisionsUsed() != null) {
            throw new InvalidRequestException("revisionsUsed can only be set on a revision limit item");
        }
        AgreementItem saved = agreementItemRepository.save(AgreementItem.builder()
                .project(project)
                .type(request.type())
                .value(request.value().trim())
                .sourceQuote(request.sourceQuote().trim())
                .page(request.page())
                .confirmationStatus(request.confirmationStatus() != null
                        ? request.confirmationStatus()
                        : ConfirmationStatus.PENDING)
                .revisionsUsed(request.revisionsUsed())
                .build());
        return agreementItemMapper.toResponse(saved);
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
    @Transactional(readOnly = true)
    public List<PaymentMilestoneResponse> getProjectMilestones(Long projectId) {
        requireProject(projectId);
        return paymentMilestoneMapper.toResponses(paymentMilestoneRepository.findByProjectIdOrderByIdAsc(projectId));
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
    @Transactional(readOnly = true)
    public List<MessageResponse> getProjectMessages(Long projectId) {
        requireProject(projectId);
        return messageMapper.toResponses(messageRepository.findByProjectIdOrderBySentAtAsc(projectId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReminderResponse> getProjectReminders(Long projectId) {
        requireProject(projectId);
        return reminderMapper.toResponses(reminderRepository.findByProjectIdOrderByScheduledAtAsc(projectId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<EffortCatalogItemResponse> getEffortCatalog(Long projectId) {
        requireProject(projectId);
        return rateCardItemMapper.toEffortCatalogResponses(
                rateCardItemRepository.findByProjectIdOrderByIdAsc(projectId));
    }

    @Override
    @Transactional
    public EffortCatalogItemResponse createEffortCatalogItem(Long projectId, EffortCatalogItemRequest request) {
        Project project = requireProject(projectId);
        RateCardItem saved = rateCardItemRepository.save(RateCardItem.builder()
                .project(project)
                .category(request.category().trim())
                .description(request.description().trim())
                .standardHours(request.standardHours())
                .build());
        return rateCardItemMapper.toEffortCatalogResponse(saved);
    }

    @Override
    @Transactional
    public EffortCatalogItemResponse updateEffortCatalogItem(
            Long projectId, Long itemId, EffortCatalogItemRequest request) {
        requireProject(projectId);
        RateCardItem item = rateCardItemRepository.findByIdAndProjectId(itemId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Effort catalog item not found: " + itemId));
        item.setCategory(request.category().trim());
        item.setDescription(request.description().trim());
        item.setStandardHours(request.standardHours());
        return rateCardItemMapper.toEffortCatalogResponse(rateCardItemRepository.save(item));
    }

    @Override
    @Transactional
    public void deleteEffortCatalogItem(Long projectId, Long itemId) {
        requireProject(projectId);
        RateCardItem item = rateCardItemRepository.findByIdAndProjectId(itemId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Effort catalog item not found: " + itemId));
        rateCardItemRepository.delete(item);
    }

    @Override
    @Transactional
    public void deleteProject(Long projectId, String ownerKey) {
        Project project = requireProjectInWorkspace(projectId, ownerKey);
        if (projectCascadeDeleter != null) {
            projectCascadeDeleter.deleteProjectAndChildren(project);
        } else {
            projectRepository.delete(project);
        }
    }

    private Project requireProject(Long projectId) {
        return projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));
    }

    private Project requireProjectInWorkspace(Long projectId, String ownerKey) {
        return projectRepository.findByIdAndOwnerKey(projectId, ownerKey)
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
