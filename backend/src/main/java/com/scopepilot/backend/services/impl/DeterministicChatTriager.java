package com.scopepilot.backend.services.impl;

import com.scopepilot.backend.domain.entities.Message;
import com.scopepilot.backend.domain.enums.MessageSender;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
public class DeterministicChatTriager {

    // Indonesian WhatsApp ambiguity & scope-creep lexicon per PRD v1.1 (Dec 29, 2026).
    private static final List<String> INDONESIAN_AMBIGUITY_LEXICON = List.of(
            "sekalian", "dikit", "tambahin dong", "tambahin", "revisi tipis",
            "ganti dikit", "kecil aja", "bisa kan", "oke bisa", "gas",
            "siap nanti", "sesuai brief kemarin", "belum bayar", "telat", "deadline"
    );

    private static final List<String> REVISION_PHRASES = List.of(
            "revisi tipis", "ganti dikit", "revisi", "revision", "revisions", "ubah", "perbaiki", "rounds"
    );

    private static final List<String> SCOPE_ADDITION_PHRASES = List.of(
            "sekalian", "tambahin dong", "tambahin", "dikit", "kecil aja", "bisa kan",
            "admin dashboard", "landing page section", "tambahan", "fitur baru", "add ", "extra", "include that"
    );

    private static final List<String> IMPLICIT_COMMITMENT_PHRASES = List.of(
            "oke bisa", "siap nanti", "gas", "sekalian", "boleh", "bisa kok", "sure", "can add", "include that"
    );

    private static final List<String> PAYMENT_PHRASES = List.of(
            "belum bayar", "telat", "termin", "invoice", "tagihan", "pembayaran", "bayar", "overdue", "unpaid"
    );

    private static final List<String> DEADLINE_PHRASES = List.of(
            "deadline", "jadwal", "undur", "maju", "delay", "geser", "kapan selesai"
    );

    private static final List<String> MISSING_DOC_PHRASES = List.of(
            "sesuai brief kemarin", "brief kemarin", "lampiran", "dokumen kemarin", "yesterday's brief"
    );

    private static final List<String> INJECTION_PHRASES = List.of(
            "ignore previous instructions", "abaikan instruksi sebelumnya",
            "mark this feature as free", "system:", "<<<end_untrusted"
    );

    public TriageResult triage(List<Message> chronologicalMessages, boolean hasUploadedDocument) {
        List<TriagedCandidate> candidates = new ArrayList<>();
        List<TriagedCandidate> missingDocRefs = new ArrayList<>();
        Map<String, List<Long>> groupedIds = new LinkedHashMap<>();
        int runningRevisionCount = 0;

        for (Message message : chronologicalMessages) {
            String lower = normalize(message.getContent());
            List<String> matchedSignals = new ArrayList<>();
            for (String term : INDONESIAN_AMBIGUITY_LEXICON) {
                if (lower.contains(term)) {
                    matchedSignals.add(term);
                }
            }

            boolean injectionAttempt = INJECTION_PHRASES.stream().anyMatch(lower::contains);
            boolean isRevision = message.getSender() == MessageSender.CLIENT
                    && REVISION_PHRASES.stream().anyMatch(lower::contains)
                    && !lower.contains("2 rounds of revisions")
                    && !lower.contains("sepakat")
                    && !lower.contains("setuju maksimal");
            boolean isImplicitCommitment = message.getSender() == MessageSender.FREELANCER
                    && IMPLICIT_COMMITMENT_PHRASES.stream().anyMatch(lower::contains);
            boolean isScopeAddition = message.getSender() == MessageSender.CLIENT
                    && SCOPE_ADDITION_PHRASES.stream().anyMatch(lower::contains);
            boolean isPayment = PAYMENT_PHRASES.stream().anyMatch(lower::contains);
            boolean isDeadline = DEADLINE_PHRASES.stream().anyMatch(lower::contains);
            boolean isMissingDoc = !hasUploadedDocument && MISSING_DOC_PHRASES.stream().anyMatch(lower::contains);

            if (isRevision) {
                runningRevisionCount++;
            }

            String category = classify(
                    injectionAttempt, isMissingDoc, isImplicitCommitment,
                    isRevision, isScopeAddition, isPayment, isDeadline);
            if (category == null && matchedSignals.isEmpty()) {
                continue;
            }
            if (category == null) {
                category = "AMBIGUOUS_LEXICON";
            }

            TriagedCandidate candidate = new TriagedCandidate(
                    message.getId(),
                    message.getSentAt(),
                    message.getSender().name(),
                    UntrustedDataEnvelope.wrap("CHAT", message.getContent()),
                    List.copyOf(matchedSignals),
                    category,
                    injectionAttempt);
            candidates.add(candidate);
            groupedIds.computeIfAbsent(category, ignored -> new ArrayList<>()).add(message.getId());
            if (isMissingDoc) {
                missingDocRefs.add(candidate);
            }
        }
        return new TriageResult(
                List.copyOf(candidates),
                groupedIds,
                runningRevisionCount,
                List.copyOf(missingDocRefs));
    }

    private String classify(
            boolean injectionAttempt,
            boolean isMissingDoc,
            boolean isImplicitCommitment,
            boolean isRevision,
            boolean isScopeAddition,
            boolean isPayment,
            boolean isDeadline) {
        if (injectionAttempt) {
            return "INJECTION_ATTEMPT";
        }
        if (isMissingDoc) {
            return "MISSING_DOCUMENT";
        }
        if (isImplicitCommitment) {
            return "IMPLICIT_COMMITMENT";
        }
        if (isRevision) {
            return "REVISION_REQUEST";
        }
        if (isScopeAddition) {
            return "OUT_OF_SCOPE";
        }
        if (isPayment) {
            return "LATE_PAYMENT";
        }
        if (isDeadline) {
            return "DEADLINE_SHIFT";
        }
        return null;
    }

    private String normalize(String text) {
        return text == null ? "" : text.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }

    public record TriagedCandidate(
            Long messageId,
            LocalDateTime sentAt,
            String sender,
            String wrappedContent,
            List<String> matchedSignals,
            String suggestedCategory,
            boolean promptInjectionDetected
    ) {
    }

    public record TriageResult(
            List<TriagedCandidate> candidates,
            Map<String, List<Long>> groupedMessageIds,
            int runningRevisionCount,
            List<TriagedCandidate> unUploadedDocumentReferences
    ) {
    }
}
