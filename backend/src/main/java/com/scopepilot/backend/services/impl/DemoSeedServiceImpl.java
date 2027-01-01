package com.scopepilot.backend.services.impl;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.scopepilot.backend.domain.dto.AuditDisclaimer;
import com.scopepilot.backend.domain.dto.DemoResetResponse;
import com.scopepilot.backend.domain.dto.DemoSeedResponse;
import com.scopepilot.backend.domain.entities.AgreementItem;
import com.scopepilot.backend.domain.entities.Message;
import com.scopepilot.backend.domain.entities.PaymentMilestone;
import com.scopepilot.backend.domain.entities.Project;
import com.scopepilot.backend.domain.entities.RateCardItem;
import com.scopepilot.backend.domain.enums.AgreementItemType;
import com.scopepilot.backend.domain.enums.ConfirmationStatus;
import com.scopepilot.backend.domain.enums.MessageSender;
import com.scopepilot.backend.domain.enums.PaymentStatus;
import com.scopepilot.backend.domain.enums.ProjectStatus;
import com.scopepilot.backend.mappers.AgreementItemMapper;
import com.scopepilot.backend.mappers.PaymentMilestoneMapper;
import com.scopepilot.backend.mappers.ProjectMapper;
import com.scopepilot.backend.mappers.RateCardItemMapper;
import com.scopepilot.backend.repositories.AgreementItemRepository;
import com.scopepilot.backend.repositories.MessageRepository;
import com.scopepilot.backend.repositories.PaymentMilestoneRepository;
import com.scopepilot.backend.repositories.ProjectRepository;
import com.scopepilot.backend.repositories.RateCardItemRepository;
import com.scopepilot.backend.services.DemoSeedService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class DemoSeedServiceImpl implements DemoSeedService {

    static final String DEMO_KEY = "coffee-shop-landing-page";

    // Byte-for-byte copies of frontend/fixtures, which are the source of truth.
    private static final DemoFixture COFFEE_SHOP = loadFixture("demo/coffee-shop.json");
    private static final DemoFixture UMKM_LOGO = loadFixture("demo/logo-umkm.json");
    private static final DemoFixture PROMO_VIDEO = loadFixture("demo/video-promo.json");

    private final ProjectRepository projectRepository;
    private final RateCardItemRepository rateCardItemRepository;
    private final AgreementItemRepository agreementItemRepository;
    private final PaymentMilestoneRepository paymentMilestoneRepository;
    private final MessageRepository messageRepository;
    private final ProjectMapper projectMapper;
    private final RateCardItemMapper rateCardItemMapper;
    private final AgreementItemMapper agreementItemMapper;
    private final PaymentMilestoneMapper paymentMilestoneMapper;
    private final ProjectCascadeDeleter projectCascadeDeleter;

    @Autowired
    public DemoSeedServiceImpl(
            ProjectRepository projectRepository,
            RateCardItemRepository rateCardItemRepository,
            AgreementItemRepository agreementItemRepository,
            PaymentMilestoneRepository paymentMilestoneRepository,
            MessageRepository messageRepository,
            ProjectMapper projectMapper,
            RateCardItemMapper rateCardItemMapper,
            AgreementItemMapper agreementItemMapper,
            PaymentMilestoneMapper paymentMilestoneMapper,
            ProjectCascadeDeleter projectCascadeDeleter) {
        this.projectRepository = projectRepository;
        this.rateCardItemRepository = rateCardItemRepository;
        this.agreementItemRepository = agreementItemRepository;
        this.paymentMilestoneRepository = paymentMilestoneRepository;
        this.messageRepository = messageRepository;
        this.projectMapper = projectMapper;
        this.rateCardItemMapper = rateCardItemMapper;
        this.agreementItemMapper = agreementItemMapper;
        this.paymentMilestoneMapper = paymentMilestoneMapper;
        this.projectCascadeDeleter = projectCascadeDeleter;
    }

    public DemoSeedServiceImpl(
            ProjectRepository projectRepository,
            RateCardItemRepository rateCardItemRepository,
            AgreementItemRepository agreementItemRepository,
            PaymentMilestoneRepository paymentMilestoneRepository,
            MessageRepository messageRepository,
            ProjectMapper projectMapper,
            RateCardItemMapper rateCardItemMapper,
            AgreementItemMapper agreementItemMapper,
            PaymentMilestoneMapper paymentMilestoneMapper) {
        this(projectRepository, rateCardItemRepository, agreementItemRepository, paymentMilestoneRepository,
                messageRepository, projectMapper, rateCardItemMapper, agreementItemMapper,
                paymentMilestoneMapper, null);
    }

    @Override
    @Transactional
    public DemoSeedResponse seedCoffeeShopDemo(String ownerKey) {
        return projectRepository.findByOwnerKeyAndDemoKey(ownerKey, DEMO_KEY)
                .map(existing -> toResponse(existing, false))
                .orElseGet(() -> toResponse(createDemoProject(ownerKey, COFFEE_SHOP), true));
    }

    @Override
    @Transactional
    public DemoResetResponse resetAllDemos(String ownerKey) {
        // Strictly scope reset to demo projects within this visitor's workspace.
        List<Project> existingDemos = projectRepository.findByOwnerKeyAndDemoTrue(ownerKey).stream()
                .filter(Project::isDemo)
                .toList();
        if (!existingDemos.isEmpty()) {
            if (projectCascadeDeleter != null) {
                existingDemos.forEach(projectCascadeDeleter::deleteProjectAndChildren);
            } else {
                projectRepository.deleteAll(existingDemos);
                projectRepository.flush();
            }
        }
        Project coffeeShop = createDemoProject(ownerKey, COFFEE_SHOP);
        Project umkmLogo = createDemoProject(ownerKey, UMKM_LOGO);
        Project promoVideo = createDemoProject(ownerKey, PROMO_VIDEO);
        return new DemoResetResponse(
                List.of(
                        toResponse(coffeeShop, true),
                        toResponse(umkmLogo, true),
                        toResponse(promoVideo, true)),
                AuditDisclaimer.ESTIMATE_ONLY);
    }

    private Project createDemoProject(String ownerKey, DemoFixture fixture) {
        Project project = projectRepository.save(Project.builder()
                .ownerKey(ownerKey)
                .name(fixture.name())
                .clientName(fixture.clientName())
                .hourlyRate(twoDecimals(fixture.hourlyRate()))
                .status(ProjectStatus.ACTIVE)
                .demo(true)
                .demoKey(fixture.demoKey())
                .build());

        rateCardItemRepository.saveAll(fixture.rateCard().stream()
                .map(item -> RateCardItem.builder()
                        .project(project)
                        .category(item.category())
                        .description(item.description())
                        .standardHours(twoDecimals(item.standardHours()))
                        .build())
                .toList());

        agreementItemRepository.saveAll(fixture.agreementItems().stream()
                .map(item -> AgreementItem.builder()
                        .project(project)
                        .type(item.type())
                        .value(item.value())
                        .sourceQuote(item.sourceQuote())
                        .page(item.page())
                        .confirmationStatus(item.confirmationStatus())
                        .revisionsUsed(item.revisionsUsed())
                        .build())
                .toList());

        paymentMilestoneRepository.saveAll(fixture.milestones().stream()
                .map(item -> PaymentMilestone.builder()
                        .project(project)
                        .milestoneName(item.milestoneName())
                        .amount(twoDecimals(item.amount()))
                        .dueDate(item.dueDate())
                        .status(item.status())
                        .paidDate(item.paidDate())
                        .build())
                .toList());

        messageRepository.saveAll(fixture.messages().stream()
                .map(item -> Message.builder()
                        .project(project)
                        .sentAt(item.sentAt())
                        .sender(item.sender())
                        .content(item.content())
                        .sourceId("demo-seed")
                        .dedupHash(ChatExportParser.dedupHash(item.sentAt(), item.sender(), item.content()))
                        .build())
                .toList());

        return project;
    }

    private DemoSeedResponse toResponse(Project project, boolean created) {
        return new DemoSeedResponse(
                created,
                projectMapper.toResponse(project),
                rateCardItemMapper.toResponses(rateCardItemRepository.findByProjectIdOrderByIdAsc(project.getId())),
                agreementItemMapper.toResponses(agreementItemRepository.findByProjectIdOrderByIdAsc(project.getId())),
                paymentMilestoneMapper.toResponses(paymentMilestoneRepository.findByProjectIdOrderByIdAsc(project.getId())),
                AuditDisclaimer.ESTIMATE_ONLY);
    }

    private static BigDecimal twoDecimals(BigDecimal value) {
        return value.setScale(2, RoundingMode.UNNECESSARY);
    }

    private static DemoFixture loadFixture(String path) {
        try (InputStream input = new ClassPathResource(path).getInputStream()) {
            return JsonMapper.builder().build().readValue(input, DemoFixture.class);
        } catch (IOException exception) {
            throw new UncheckedIOException("Demo fixture could not be read: " + path, exception);
        }
    }

    // contract and freelancerName are frontend-only and not persisted.
    @JsonIgnoreProperties({"contract", "freelancerName"})
    record DemoFixture(
            String demoKey,
            String name,
            String clientName,
            BigDecimal hourlyRate,
            List<RateCardFixture> rateCard,
            List<AgreementFixture> agreementItems,
            List<MilestoneFixture> milestones,
            List<MessageFixture> messages) {
    }

    record RateCardFixture(String category, String description, BigDecimal standardHours) {
    }

    record AgreementFixture(AgreementItemType type, String value, String sourceQuote, int page,
                            ConfirmationStatus confirmationStatus, Integer revisionsUsed) {
    }

    record MilestoneFixture(String milestoneName, BigDecimal amount, LocalDate dueDate,
                            PaymentStatus status, LocalDate paidDate) {
    }

    record MessageFixture(LocalDateTime sentAt, MessageSender sender, String content) {
    }
}
