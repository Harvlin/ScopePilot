package com.scopepilot.backend.services.impl;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Paragraph;
import com.lowagie.text.pdf.PdfWriter;
import com.scopepilot.backend.domain.dto.AuditDisclaimer;
import com.scopepilot.backend.domain.entities.Action;
import com.scopepilot.backend.domain.entities.Finding;
import com.scopepilot.backend.domain.entities.Project;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.util.Locale;

@Component
public class ChangeOrderPdfGenerator {

    private final int defaultSimulatedFailures;

    @Autowired
    public ChangeOrderPdfGenerator(
            @Value("${scopepilot.pdf.simulate-failures:0}") int defaultSimulatedFailures) {
        this.defaultSimulatedFailures = Math.max(0, defaultSimulatedFailures);
    }

    public ChangeOrderPdfGenerator() {
        this(0);
    }

    public int defaultSimulatedFailures() {
        return defaultSimulatedFailures;
    }

    public byte[] generate(Action action, boolean finalized) {
        Finding finding = action.getFinding();
        Project project = finding.getProject();

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document();
        try {
            PdfWriter.getInstance(document, out);
            document.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16);
            Font headingFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11);
            Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 10);

            document.add(new Paragraph(
                    finalized ? "CHANGE ORDER (FINALIZED)" : "CHANGE ORDER (DRAFT)", titleFont));
            document.add(new Paragraph("Date: " + LocalDate.now(), bodyFont));
            document.add(new Paragraph("Project: " + project.getName() + " | Client: " + project.getClientName(), bodyFont));
            document.add(new Paragraph("Action ID: " + action.getId() + " | Finding ID: " + finding.getId()
                    + " (" + finding.getType().name() + ")", bodyFont));
            document.add(new Paragraph(" "));

            document.add(new Paragraph("Impact Summary", headingFont));
            document.add(new Paragraph("Estimated Hours: " + formatDecimal(finding.getEstimatedHours()) + " hours", bodyFont));
            document.add(new Paragraph("Hourly Rate: " + formatRupiah(project.getHourlyRate()), bodyFont));
            document.add(new Paragraph("Estimated Extra Cost: " + formatRupiah(finding.getEstimatedCost()), bodyFont));
            document.add(new Paragraph("Deadline Shift: +" + finding.getDeadlineShiftDays() + " day(s)", bodyFont));
            document.add(new Paragraph(" "));

            document.add(new Paragraph("Change Order Scope & Notes", headingFont));
            String content = action.getDraftContent() == null ? "" : action.getDraftContent();
            document.add(new Paragraph(content, bodyFont));
            document.add(new Paragraph(" "));

            document.add(new Paragraph("Notice: " + AuditDisclaimer.ESTIMATE_ONLY, bodyFont));
            document.close();
            return out.toByteArray();
        } catch (DocumentException exception) {
            throw new IllegalStateException("Failed to generate change order PDF", exception);
        }
    }

    public String generatePlainTextFallback(Action action, boolean finalized) {
        Finding finding = action.getFinding();
        Project project = finding.getProject();
        return (finalized ? "CHANGE ORDER (FINALIZED - PLAIN TEXT FALLBACK)" : "CHANGE ORDER (DRAFT - PLAIN TEXT FALLBACK)") + "\n"
                + "Date: " + LocalDate.now() + "\n"
                + "Project: " + project.getName() + " | Client: " + project.getClientName() + "\n"
                + "Action ID: " + action.getId() + " | Finding ID: " + finding.getId()
                + " (" + finding.getType().name() + ")\n"
                + "Estimated Hours: " + formatDecimal(finding.getEstimatedHours()) + " hours\n"
                + "Hourly Rate: " + formatRupiah(project.getHourlyRate()) + "\n"
                + "Estimated Extra Cost: " + formatRupiah(finding.getEstimatedCost()) + "\n"
                + "Deadline Shift: +" + finding.getDeadlineShiftDays() + " day(s)\n\n"
                + (action.getDraftContent() == null ? "" : action.getDraftContent()) + "\n\n"
                + "Notice: " + AuditDisclaimer.ESTIMATE_ONLY;
    }

    private String formatDecimal(BigDecimal value) {
        return value == null ? "0.00" : value.toPlainString();
    }

    private String formatRupiah(BigDecimal amount) {
        if (amount == null) {
            return "Rp0";
        }
        NumberFormat format = NumberFormat.getNumberInstance(Locale.US);
        format.setMaximumFractionDigits(0);
        return "Rp" + format.format(amount);
    }
}
