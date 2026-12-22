package com.scopepilot.backend.validators;

import com.scopepilot.backend.exceptions.InvalidRequestException;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

@Component
public class DraftMessageGuardrail {

    // PRD 5.5: draft messages must not contain threats, accusations, or legal claims.
    private static final List<Pattern> DISALLOWED_PATTERNS = List.of(
            Pattern.compile("\\b(sue|lawsuit|litigat\\w*|legal action|court|attorney|lawyer|breach of contract|subpoena)\\b",
                    Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\b(threaten|or else|blacklist|expose you|report you)\\b",
                    Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\b(you lied|fraud|scam|dishonest|stealing|refuse to pay)\\b",
                    Pattern.CASE_INSENSITIVE));

    public void validate(String content) {
        if (content == null || content.isBlank()) {
            throw new InvalidRequestException("Draft content must not be blank");
        }
        String normalized = content.toLowerCase(Locale.ROOT);
        for (Pattern pattern : DISALLOWED_PATTERNS) {
            if (pattern.matcher(normalized).find()) {
                throw new InvalidRequestException(
                        "Draft violates messaging guardrail: avoid threats, accusations, or legal claims");
            }
        }
    }
}
