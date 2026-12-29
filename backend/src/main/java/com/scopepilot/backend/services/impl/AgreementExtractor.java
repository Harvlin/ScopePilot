package com.scopepilot.backend.services.impl;

import com.scopepilot.backend.domain.entities.AgreementItem;
import com.scopepilot.backend.domain.entities.Project;
import com.scopepilot.backend.domain.enums.AgreementItemType;
import com.scopepilot.backend.domain.enums.ConfirmationStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
@RequiredArgsConstructor
public class AgreementExtractor {

    private static final Pattern REVISION_NUMBER = Pattern.compile("\\b(\\d+)\\s*(?:rounds?|kali|x)?\\s*revis", Pattern.CASE_INSENSITIVE);
    private static final Pattern PRICE_PATTERN = Pattern.compile("Rp\\s*[0-9.,]+", Pattern.CASE_INSENSITIVE);
    private static final Pattern ISO_DATE = Pattern.compile("\\b(20\\d{2}-\\d{2}-\\d{2})\\b");

    public List<AgreementItem> extractItems(
            Project project,
            List<PdfTextExtractor.ExtractedPage> pages) {
        List<AgreementItem> extracted = new ArrayList<>();
        for (PdfTextExtractor.ExtractedPage page : pages) {
            String text = page.text();
            if (text == null || text.isBlank()) {
                continue;
            }
            for (String line : text.split("\\R")) {
                String trimmed = line.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                String lower = trimmed.toLowerCase(Locale.ROOT);
                if (lower.contains("revisi") || lower.contains("revision")) {
                    Matcher number = REVISION_NUMBER.matcher(trimmed);
                    if (number.find()) {
                        extracted.add(build(project, AgreementItemType.REVISION_LIMIT,
                                number.group(1), trimmed, page.pageNumber(), ConfirmationStatus.PENDING, 0));
                    } else if (lower.contains("needed") || lower.contains("reasonable") || lower.contains("seperlunya")
                            || lower.contains("secukupnya") || lower.contains("agreed")) {
                        extracted.add(build(project, AgreementItemType.REVISION_LIMIT,
                                "unclear", trimmed, page.pageNumber(), ConfirmationStatus.AMBIGUOUS, 0));
                    }
                } else if (lower.contains("50:50") || lower.contains("termin") || lower.contains("payment")) {
                    extracted.add(build(project, AgreementItemType.PAYMENT,
                            lower.contains("50:50") ? "50:50" : trimmed, trimmed,
                            page.pageNumber(), ConfirmationStatus.PENDING, null));
                } else if (PRICE_PATTERN.matcher(trimmed).find() && (lower.contains("fee") || lower.contains("total") || lower.contains("biaya"))) {
                    Matcher priceMatcher = PRICE_PATTERN.matcher(trimmed);
                    if (priceMatcher.find()) {
                        extracted.add(build(project, AgreementItemType.PRICE,
                                priceMatcher.group().replace(" ", ""), trimmed,
                                page.pageNumber(), ConfirmationStatus.PENDING, null));
                    }
                } else if (lower.contains("deadline") || lower.contains("due on") || lower.contains("selesai")) {
                    Matcher dateMatcher = ISO_DATE.matcher(trimmed);
                    String val = dateMatcher.find() ? dateMatcher.group(1) : trimmed;
                    extracted.add(build(project, AgreementItemType.DEADLINE,
                            val, trimmed, page.pageNumber(), ConfirmationStatus.PENDING, null));
                } else if (lower.contains("deliver") || lower.contains("landing page") || lower.contains("section") || lower.contains("scope")) {
                    extracted.add(build(project, AgreementItemType.DELIVERABLE,
                            trimmed, trimmed, page.pageNumber(), ConfirmationStatus.PENDING, null));
                }
            }
        }
        return extracted;
    }

    private AgreementItem build(
            Project project,
            AgreementItemType type,
            String value,
            String sourceQuote,
            int page,
            ConfirmationStatus status,
            Integer revisionsUsed) {
        return AgreementItem.builder()
                .project(project)
                .type(type)
                .value(value.length() > 1000 ? value.substring(0, 1000) : value)
                .sourceQuote(sourceQuote)
                .page(Math.max(1, page))
                .confirmationStatus(status)
                .revisionsUsed(revisionsUsed)
                .build();
    }
}
