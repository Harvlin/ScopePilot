package com.scopepilot.backend;

import com.scopepilot.backend.domain.entities.Action;
import com.scopepilot.backend.domain.entities.Finding;
import com.scopepilot.backend.domain.entities.Project;
import com.scopepilot.backend.domain.enums.ActionStatus;
import com.scopepilot.backend.domain.enums.ActionTier;
import com.scopepilot.backend.domain.enums.ActionType;
import com.scopepilot.backend.domain.enums.FindingStatus;
import com.scopepilot.backend.domain.enums.FindingType;
import com.scopepilot.backend.exceptions.InvalidRequestException;
import com.scopepilot.backend.repositories.ActionRepository;
import com.scopepilot.backend.repositories.AgreementItemRepository;
import com.scopepilot.backend.repositories.MessageRepository;
import com.scopepilot.backend.repositories.PaymentMilestoneRepository;
import com.scopepilot.backend.repositories.ProjectRepository;
import com.scopepilot.backend.repositories.RateCardItemRepository;
import com.scopepilot.backend.repositories.ReminderRepository;
import com.scopepilot.backend.services.ProjectIngestionService;
import com.scopepilot.backend.services.impl.AgentToolContext;
import com.scopepilot.backend.services.impl.AgentToolRegistry;
import com.scopepilot.backend.services.impl.ChangeOrderPdfGenerator;
import com.scopepilot.backend.services.impl.DeadlineRescheduler;
import com.scopepilot.backend.services.impl.ImpactCalculator;
import com.scopepilot.backend.services.impl.PdfTextExtractor;
import com.scopepilot.backend.services.impl.DenyByDefaultApprovalGate;
import com.scopepilot.backend.services.impl.AgentToolSet;
import com.scopepilot.backend.services.impl.SandboxEmailSender;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PdfExtractionAndPlainTextFallbackTest {

    @Test
    void extractsPageNumberedTextAndRejectsBlankPdf() throws Exception {
        ByteArrayOutputStream pdfOut = new ByteArrayOutputStream();
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream stream = new PDPageContentStream(doc, page)) {
                stream.beginText();
                stream.setFont(PDType1Font.HELVETICA, 12);
                stream.newLineAtOffset(50, 700);
                stream.showText("Total project fee is Rp10,000,000 with revisions as needed.");
                stream.endText();
            }
            doc.save(pdfOut);
        }

        PdfTextExtractor extractor = new PdfTextExtractor();
        var extracted = extractor.extract(new ByteArrayInputStream(pdfOut.toByteArray()), "contract.pdf");
        assertThat(extracted.pageCount()).isEqualTo(1);
        assertThat(extracted.combinedText()).contains("[Page 1]").contains("Rp10,000,000");

        ByteArrayOutputStream blankOut = new ByteArrayOutputStream();
        try (PDDocument blank = new PDDocument()) {
            blank.addPage(new PDPage());
            blank.save(blankOut);
        }
        assertThatThrownBy(() -> extractor.extract(new ByteArrayInputStream(blankOut.toByteArray()), "scan.pdf"))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("scanned image PDFs");
    }

    @Test
    void draftChangeOrderFallsBackToPlainTextWhenPdfFails() throws Exception {
        Project project = Project.builder().id(1L).name("Coffee Shop").clientName("Toko Kopi")
                .hourlyRate(new BigDecimal("100000.00")).build();
        Finding finding = Finding.builder().id(5L).project(project).type(FindingType.OUT_OF_SCOPE)
                .estimatedHours(new BigDecimal("12.00")).estimatedCost(new BigDecimal("1200000.00"))
                .deadlineShiftDays(2).status(FindingStatus.OPEN).build();
        Action draftAction = Action.builder().id(99L).finding(finding).type(ActionType.DRAFT_CHANGE_ORDER)
                .tier(ActionTier.T1).status(ActionStatus.DRAFT).draftContent("Add admin dashboard").build();

        ActionRepository actionRepo = mock(ActionRepository.class);
        when(actionRepo.findWithProjectById(99L)).thenReturn(Optional.of(draftAction));

        var toolSet = new AgentToolSet(
                mock(ProjectRepository.class), mock(AgreementItemRepository.class),
                mock(PaymentMilestoneRepository.class), mock(MessageRepository.class),
                mock(RateCardItemRepository.class), mock(ReminderRepository.class),
                actionRepo, mock(ProjectIngestionService.class), mock(ImpactCalculator.class),
                new ChangeOrderPdfGenerator(), new SandboxEmailSender(true, 0),
                mock(DeadlineRescheduler.class));
        var registry = new AgentToolRegistry(toolSet, new DenyByDefaultApprovalGate());

        var result = registry.execute("draft_change_order",
                new AgentToolContext(UUID.randomUUID(), 1L, null),
                Map.of("actionId", 99L, "simulatePdfFailure", true));

        assertThat(result.data().get("fallbackChannel")).isEqualTo("PLAIN_TEXT_CHANGE_ORDER");
        assertThat((String) result.data().get("copyPasteText"))
                .contains("PLAIN TEXT FALLBACK")
                .contains("Estimate only, not legal advice.");
    }
}
