package com.scopepilot.backend.services.impl;

import com.scopepilot.backend.exceptions.InvalidRequestException;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

@Component
public class PdfTextExtractor {

    public ExtractedDocument extract(InputStream inputStream, String filename) {
        if (inputStream == null) {
            throw new InvalidRequestException("PDF stream must not be null");
        }
        try (PDDocument document = PDDocument.load(inputStream)) {
            if (document.isEncrypted()) {
                throw new InvalidRequestException("Encrypted PDFs are not supported");
            }
            int pageCount = document.getNumberOfPages();
            if (pageCount == 0) {
                throw new InvalidRequestException("Uploaded PDF contains no pages");
            }
            PDFTextStripper stripper = new PDFTextStripper();
            List<ExtractedPage> pages = new ArrayList<>();
            StringBuilder combined = new StringBuilder();
            boolean hasText = false;
            for (int page = 1; page <= pageCount; page++) {
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                String text = stripper.getText(document);
                String trimmed = text == null ? "" : text.trim();
                if (!trimmed.isEmpty()) {
                    hasText = true;
                }
                pages.add(new ExtractedPage(page, trimmed));
                if (!trimmed.isEmpty()) {
                    if (!combined.isEmpty()) {
                        combined.append("\n\n");
                    }
                    combined.append("[Page ").append(page).append("]\n").append(trimmed);
                }
            }
            if (!hasText) {
                throw new InvalidRequestException(
                        "No extractable text found in '" + filename + "'; scanned image PDFs are not supported");
            }
            return new ExtractedDocument(pageCount, List.copyOf(pages), combined.toString());
        } catch (InvalidRequestException exception) {
            throw exception;
        } catch (IOException exception) {
            throw new InvalidRequestException("Could not read PDF file '" + filename + "': " + exception.getMessage());
        }
    }

    public record ExtractedPage(int pageNumber, String text) {
    }

    public record ExtractedDocument(int pageCount, List<ExtractedPage> pages, String combinedText) {
    }
}
