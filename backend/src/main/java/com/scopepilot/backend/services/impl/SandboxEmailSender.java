package com.scopepilot.backend.services.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@Slf4j
@Component
public class SandboxEmailSender {

    private final boolean sandboxMode;
    private final int defaultSimulatedFailures;

    public SandboxEmailSender(
            @Value("${scopepilot.email.sandbox-mode:true}") boolean sandboxMode,
            @Value("${scopepilot.email.simulate-failures:0}") int defaultSimulatedFailures) {
        this.sandboxMode = sandboxMode;
        this.defaultSimulatedFailures = Math.max(0, defaultSimulatedFailures);
    }

    public EmailSendResult sendWithSingleRetry(
            String recipientEmail,
            String recipientPhone,
            String subject,
            String body,
            Integer simulatedFailuresOverride) {
        int remainingFailures = simulatedFailuresOverride != null
                ? Math.max(0, simulatedFailuresOverride)
                : defaultSimulatedFailures;
        String provider = sandboxMode ? "resend-sandbox" : "resend";

        String lastError = null;
        int attempts = 0;
        for (int attempt = 1; attempt <= 2; attempt++) {
            attempts = attempt;
            if (remainingFailures > 0) {
                remainingFailures--;
                lastError = "Resend sandbox transient error on attempt " + attempt;
                log.warn("Email send failed for '{}' (attempt {}/2): {}", recipientEmail, attempt, lastError);
                continue;
            }
            log.info("Sent {} email to '{}' with subject '{}'", provider, recipientEmail, subject);
            return new EmailSendResult(true, attempts, provider, null, null, null);
        }

        String waMeUrl = buildWaMeUrl(recipientPhone, body);
        return new EmailSendResult(false, attempts, provider, waMeUrl, body, lastError);
    }

    public static String buildWaMeUrl(String recipientPhone, String text) {
        String encoded = URLEncoder.encode(text == null ? "" : text, StandardCharsets.UTF_8)
                .replace("+", "%20");
        String digits = recipientPhone == null ? "" : recipientPhone.replaceAll("\\D", "");
        return digits.isEmpty()
                ? "https://wa.me/?text=" + encoded
                : "https://wa.me/" + digits + "?text=" + encoded;
    }

    public record EmailSendResult(
            boolean sent,
            int attempts,
            String provider,
            String waMeUrl,
            String copyPasteText,
            String errorMessage
    ) {
    }
}
