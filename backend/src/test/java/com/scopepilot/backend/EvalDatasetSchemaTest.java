package com.scopepilot.backend;

import com.scopepilot.backend.domain.entities.AgreementItem;
import com.scopepilot.backend.domain.entities.Finding;
import com.scopepilot.backend.domain.entities.Message;
import com.scopepilot.backend.domain.entities.PaymentMilestone;
import com.scopepilot.backend.domain.entities.Project;
import com.scopepilot.backend.domain.entities.RateCardItem;
import com.scopepilot.backend.domain.enums.AgreementItemType;
import com.scopepilot.backend.domain.enums.ConfirmationStatus;
import com.scopepilot.backend.domain.enums.FindingType;
import com.scopepilot.backend.domain.enums.MessageSender;
import com.scopepilot.backend.domain.enums.PaymentStatus;
import com.scopepilot.backend.repositories.AgreementItemRepository;
import com.scopepilot.backend.repositories.FindingRepository;
import com.scopepilot.backend.repositories.MessageRepository;
import com.scopepilot.backend.repositories.PaymentMilestoneRepository;
import com.scopepilot.backend.repositories.ProjectRepository;
import com.scopepilot.backend.repositories.RateCardItemRepository;
import com.scopepilot.backend.services.impl.ChatExportParser;
import com.scopepilot.backend.services.impl.DeterministicChatTriager;
import com.scopepilot.backend.services.impl.HistoryInvestigationService;
import com.scopepilot.backend.services.impl.ImpactCalculator;
import com.scopepilot.backend.validators.FindingEvidenceValidator;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EvalDatasetSchemaTest {

    private static final List<String> DATASETS = List.of(
            "eval/web_coffee_shop.json",
            "eval/logo_umkm.json",
            "eval/video_promo.json");

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final FindingEvidenceValidator validator = new FindingEvidenceValidator();

    @Test
    void allThreeIndonesianDatasetsMeetSchemaDistractorAndDeterministicQualityTargets() throws Exception {
        for (String path : DATASETS) {
            JsonNode root;
            try (InputStream in = new ClassPathResource(path).getInputStream()) {
                root = objectMapper.readTree(in);
            }

            JsonNode messagesNode = root.path("messages");
            assertThat(messagesNode.isArray()).isTrue();
            int messageCount = messagesNode.size();
            assertThat(messageCount).as(path + " message count").isBetween(40, 80);

            int distractorCount = 0;
            java.util.Set<Long> messageIds = new java.util.HashSet<>();
            for (JsonNode m : messagesNode) {
                messageIds.add(m.path("id").asLong());
                if ("DISTRACTOR".equals(m.path("label").asText())) {
                    distractorCount++;
                }
            }
            assertThat(distractorCount * 3).as(path + " >= 1/3 distractors").isGreaterThanOrEqualTo(messageCount);
            for (JsonNode injId : root.path("expected").path("promptInjectionMessageIds")) {
                assertThat(messageIds).as(path + " injection id exists").contains(injId.asLong());
            }

            var outcome = runScopePilotInvestigation(root);
            Set<FindingType> predictedTypes = outcome.createdFindings().stream()
                    .map(Finding::getType)
                    .collect(Collectors.toSet());
            Set<FindingType> expectedTypes = toFindingSet(root.path("expected").path("findingTypes"));

            long tp = predictedTypes.stream().filter(expectedTypes::contains).count();
            double recall = expectedTypes.isEmpty() ? 1.0 : (double) tp / expectedTypes.size();
            double precision = predictedTypes.isEmpty() ? 1.0 : (double) tp / predictedTypes.size();

            assertThat(recall).as(path + " recall").isGreaterThanOrEqualTo(0.80);
            assertThat(precision).as(path + " precision").isGreaterThanOrEqualTo(0.80);

            for (Finding f : outcome.createdFindings()) {
                JsonNode payload = objectMapper.readTree(f.getEvidencePayload());
                assertThat(validator.validate(f.getType(), payload, f.getConfidence()))
                        .isEqualTo(f.getEvidenceType());
            }

            int expectedRevisions = root.path("expected").path("expectedRevisionCount").asInt();
            assertThat(outcome.runningRevisionCount()).as(path + " revision count").isEqualTo(expectedRevisions);

            JsonNode expectedCrossing = root.path("expected").path("firstCrossingMessageId");
            if (!expectedCrossing.isNull()) {
                assertThat(messageIds).as(path + " crossing id exists").contains(expectedCrossing.asLong());
                Finding revFinding = outcome.createdFindings().stream()
                        .filter(f -> f.getType() == FindingType.REVISION_OVERAGE)
                        .findFirst().orElseThrow();
                assertThat(revFinding.getFirstCrossingMessageId()).isEqualTo(expectedCrossing.asLong());
            }
        }
    }

    HistoryInvestigationService.InvestigationOutcome runScopePilotInvestigation(JsonNode root) {
        Project project = Project.builder()
                .id(1L)
                .name(root.path("project").path("name").asText())
                .clientName(root.path("project").path("clientName").asText())
                .hourlyRate(new BigDecimal(root.path("project").path("hourlyRate").asText()))
                .build();

        List<AgreementItem> items = new ArrayList<>();
        long itemId = 1;
        for (JsonNode n : root.path("agreementItems")) {
            items.add(AgreementItem.builder()
                    .id(itemId++)
                    .project(project)
                    .type(AgreementItemType.valueOf(n.path("type").asText()))
                    .value(n.path("value").asText())
                    .sourceQuote(n.path("sourceQuote").asText())
                    .page(n.path("page").asInt(1))
                    .confirmationStatus(ConfirmationStatus.valueOf(n.path("confirmationStatus").asText()))
                    .revisionsUsed(n.hasNonNull("revisionsUsed") ? n.path("revisionsUsed").asInt() : null)
                    .build());
        }

        List<RateCardItem> catalog = new ArrayList<>();
        long catId = 1;
        for (JsonNode n : root.path("effortCatalog")) {
            catalog.add(RateCardItem.builder()
                    .id(catId++)
                    .project(project)
                    .category(n.path("category").asText())
                    .description(n.path("description").asText())
                    .standardHours(new BigDecimal(n.path("standardHours").asText()))
                    .build());
        }

        List<PaymentMilestone> milestones = new ArrayList<>();
        for (JsonNode n : root.path("milestones")) {
            milestones.add(PaymentMilestone.builder()
                    .id(n.path("id").asLong())
                    .project(project)
                    .milestoneName(n.path("milestoneName").asText())
                    .amount(new BigDecimal(n.path("amount").asText()))
                    .dueDate(LocalDate.parse(n.path("dueDate").asText()))
                    .status(PaymentStatus.valueOf(n.path("status").asText()))
                    .build());
        }

        List<Message> messages = new ArrayList<>();
        for (JsonNode n : root.path("messages")) {
            LocalDateTime sentAt = LocalDateTime.parse(n.path("sentAt").asText());
            MessageSender sender = MessageSender.valueOf(n.path("sender").asText());
            String content = n.path("content").asText();
            messages.add(Message.builder()
                    .id(n.path("id").asLong())
                    .project(project)
                    .sentAt(sentAt)
                    .sender(sender)
                    .content(content)
                    .dedupHash(ChatExportParser.dedupHash(sentAt, sender, content))
                    .build());
        }

        ProjectRepository projectRepo = mock(ProjectRepository.class);
        AgreementItemRepository agreementRepo = mock(AgreementItemRepository.class);
        PaymentMilestoneRepository milestoneRepo = mock(PaymentMilestoneRepository.class);
        MessageRepository messageRepo = mock(MessageRepository.class);
        RateCardItemRepository rateCardRepo = mock(RateCardItemRepository.class);
        FindingRepository findingRepo = mock(FindingRepository.class);

        when(projectRepo.findById(1L)).thenReturn(Optional.of(project));
        when(agreementRepo.findByProjectIdOrderByIdAsc(1L)).thenReturn(items);
        when(milestoneRepo.findByProjectIdOrderByIdAsc(1L)).thenReturn(milestones);
        when(messageRepo.findByProjectIdOrderBySentAtAsc(1L)).thenReturn(messages);
        when(rateCardRepo.findByProjectIdOrderByIdAsc(1L)).thenReturn(catalog);
        when(findingRepo.findByProjectIdOrderByIdAsc(1L)).thenReturn(List.of());
        AtomicLong ids = new AtomicLong(1);
        when(findingRepo.save(any(Finding.class))).thenAnswer(inv -> {
            Finding f = inv.getArgument(0);
            f.setId(ids.getAndIncrement());
            return f;
        });

        var investigation = new HistoryInvestigationService(
                projectRepo, agreementRepo, milestoneRepo, messageRepo, findingRepo,
                new DeterministicChatTriager(),
                new ImpactCalculator(projectRepo, rateCardRepo, agreementRepo, new BigDecimal("6")),
                validator,
                objectMapper);
        LocalDate currentDate = LocalDate.parse(root.path("currentDate").asText());
        return investigation.investigateHistory(1L, List.of(), currentDate);
    }

    private Set<FindingType> toFindingSet(JsonNode arrayNode) {
        java.util.Set<FindingType> result = java.util.EnumSet.noneOf(FindingType.class);
        for (JsonNode n : arrayNode) {
            result.add(FindingType.valueOf(n.asText()));
        }
        return result;
    }
}
