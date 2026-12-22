package com.scopepilot.backend.services.impl;

import com.scopepilot.backend.domain.dto.DemoSeedResponse;
import com.scopepilot.backend.domain.entities.AgreementItem;
import com.scopepilot.backend.domain.entities.PaymentMilestone;
import com.scopepilot.backend.domain.entities.Project;
import com.scopepilot.backend.domain.entities.RateCardItem;
import com.scopepilot.backend.domain.enums.AgreementItemType;
import com.scopepilot.backend.domain.enums.ConfirmationStatus;
import com.scopepilot.backend.domain.enums.PaymentStatus;
import com.scopepilot.backend.domain.enums.ProjectStatus;
import com.scopepilot.backend.mappers.AgreementItemMapper;
import com.scopepilot.backend.mappers.PaymentMilestoneMapper;
import com.scopepilot.backend.mappers.ProjectMapper;
import com.scopepilot.backend.mappers.RateCardItemMapper;
import com.scopepilot.backend.repositories.AgreementItemRepository;
import com.scopepilot.backend.repositories.PaymentMilestoneRepository;
import com.scopepilot.backend.repositories.ProjectRepository;
import com.scopepilot.backend.repositories.RateCardItemRepository;
import com.scopepilot.backend.services.DemoSeedService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class DemoSeedServiceImpl implements DemoSeedService {

    static final String DEMO_KEY = "coffee-shop-landing-page";

    private final ProjectRepository projectRepository;
    private final RateCardItemRepository rateCardItemRepository;
    private final AgreementItemRepository agreementItemRepository;
    private final PaymentMilestoneRepository paymentMilestoneRepository;
    private final ProjectMapper projectMapper;
    private final RateCardItemMapper rateCardItemMapper;
    private final AgreementItemMapper agreementItemMapper;
    private final PaymentMilestoneMapper paymentMilestoneMapper;

    @Override
    @Transactional
    public DemoSeedResponse seedCoffeeShopDemo() {
        return projectRepository.findByDemoKey(DEMO_KEY)
                .map(existing -> toResponse(existing, false))
                .orElseGet(() -> toResponse(createDemoProject(), true));
    }

    private Project createDemoProject() {
        Project project = projectRepository.save(Project.builder()
                .name("Coffee Shop Landing Page")
                .clientName("Toko Kopi")
                .hourlyRate(new BigDecimal("100000.00"))
                .status(ProjectStatus.ACTIVE)
                .demo(true)
                .demoKey(DEMO_KEY)
                .build());

        rateCardItemRepository.saveAll(List.of(
                rateCard(project, "Revision", "Minor UI revision", "2.00"),
                rateCard(project, "Landing page", "Add 1 landing page section", "4.00"),
                rateCard(project, "Dashboard", "Simple admin dashboard module", "12.00")));

        agreementItemRepository.saveAll(List.of(
                agreement(project, AgreementItemType.DELIVERABLE,
                        "Coffee Shop Landing Page (5 sections)",
                        "The freelancer delivers a landing page with five sections.",
                        1, ConfirmationStatus.PENDING, null),
                agreement(project, AgreementItemType.PRICE,
                        "Rp10,000,000",
                        "Total project fee is Rp10,000,000.",
                        2, ConfirmationStatus.PENDING, null),
                agreement(project, AgreementItemType.PAYMENT,
                        "50:50",
                        "Payment is split 50:50 between two milestones.",
                        2, ConfirmationStatus.PENDING, null),
                agreement(project, AgreementItemType.MILESTONE,
                        "Termin 2 (50%) before handover",
                        "Termin 2 (50%) is due before handover.",
                        3, ConfirmationStatus.PENDING, null),
                agreement(project, AgreementItemType.DEADLINE,
                        "2027-01-15",
                        "The project is due on January 15, 2027.",
                        3, ConfirmationStatus.PENDING, null),
                agreement(project, AgreementItemType.REVISION_LIMIT,
                        "unclear",
                        "reasonable minor revisions as agreed",
                        4, ConfirmationStatus.AMBIGUOUS, 2)));

        paymentMilestoneRepository.saveAll(List.of(
                PaymentMilestone.builder()
                        .project(project)
                        .milestoneName("Termin 1")
                        .amount(new BigDecimal("5000000.00"))
                        .dueDate(LocalDate.of(2026, 11, 15))
                        .status(PaymentStatus.PAID)
                        .paidDate(LocalDate.of(2026, 11, 16))
                        .build(),
                PaymentMilestone.builder()
                        .project(project)
                        .milestoneName("Termin 2")
                        .amount(new BigDecimal("5000000.00"))
                        .dueDate(LocalDate.of(2026, 12, 20))
                        .status(PaymentStatus.UNPAID)
                        .build()));

        return project;
    }

    private DemoSeedResponse toResponse(Project project, boolean created) {
        return new DemoSeedResponse(
                created,
                projectMapper.toResponse(project),
                rateCardItemMapper.toResponses(rateCardItemRepository.findByProjectIdOrderByIdAsc(project.getId())),
                agreementItemMapper.toResponses(agreementItemRepository.findByProjectIdOrderByIdAsc(project.getId())),
                paymentMilestoneMapper.toResponses(paymentMilestoneRepository.findByProjectIdOrderByIdAsc(project.getId())));
    }

    private static RateCardItem rateCard(Project project, String category, String description, String hours) {
        return RateCardItem.builder()
                .project(project)
                .category(category)
                .description(description)
                .standardHours(new BigDecimal(hours))
                .build();
    }

    private static AgreementItem agreement(Project project, AgreementItemType type, String value,
                                           String sourceQuote, int page, ConfirmationStatus status,
                                           Integer revisionsUsed) {
        return AgreementItem.builder()
                .project(project)
                .type(type)
                .value(value)
                .sourceQuote(sourceQuote)
                .page(page)
                .confirmationStatus(status)
                .revisionsUsed(revisionsUsed)
                .build();
    }
}
