package com.scopepilot.backend;

import com.scopepilot.backend.domain.enums.EvidenceType;
import com.scopepilot.backend.domain.enums.FindingType;
import com.scopepilot.backend.exceptions.EvidenceValidationException;
import com.scopepilot.backend.validators.FindingEvidenceValidator;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FindingEvidenceValidatorTest {

    private final FindingEvidenceValidator validator = new FindingEvidenceValidator();
    private final JsonMapper mapper = JsonMapper.builder().build();

    @Test
    void validatesRevisionOverageOnlyWhenUsedExceedsLimit() throws Exception {
        var payload = mapper.readTree("""
                {"message_quote":"Please make a third revision","revision_limit":2,"revisions_used":3}
                """);

        assertThat(validator.validate(FindingType.REVISION_OVERAGE, payload, new BigDecimal("0.8")))
                .isEqualTo(EvidenceType.REVISION_OVERAGE);

        var withinLimit = mapper.readTree("""
                {"message_quote":"Please make a second revision","revision_limit":2,"revisions_used":2}
                """);
        assertThatThrownBy(() ->
                validator.validate(FindingType.REVISION_OVERAGE, withinLimit, new BigDecimal("0.8")))
                .isInstanceOf(EvidenceValidationException.class);
    }

    @Test
    void latePaymentMustBeUnpaidAndStrictlyPastDue() throws Exception {
        var paidPayload = mapper.readTree("""
                {"payment_milestone":{"status":"PAID","due_date":"2026-12-20"},"current_date":"2026-12-21"}
                """);
        assertThatThrownBy(() ->
                validator.validate(FindingType.LATE_PAYMENT, paidPayload, new BigDecimal("0.9")))
                .isInstanceOf(EvidenceValidationException.class);

        var dueToday = mapper.readTree("""
                {"payment_milestone":{"status":"UNPAID","due_date":"2026-12-21"},"current_date":"2026-12-21"}
                """);
        assertThatThrownBy(() ->
                validator.validate(FindingType.LATE_PAYMENT, dueToday, new BigDecimal("0.9")))
                .isInstanceOf(EvidenceValidationException.class);
    }

    @Test
    void ambiguousEvidenceCarriesQuestionAndCandidateType() throws Exception {
        var payload = mapper.readTree("""
                {"candidate_type":"OUT_OF_SCOPE","question":"Is this additional work?"}
                """);

        assertThat(validator.validate(FindingType.AMBIGUOUS, payload, new BigDecimal("0.9"))).isNull();
    }

    @Test
    void missingEvidencePromptsForClarificationButMalformedEvidenceIsRejected() throws Exception {
        var missingDeliverables = mapper.readTree("""
                {"message_quote":"Add an admin page"}
                """);
        assertThat(validator.missingEvidenceQuestion(FindingType.OUT_OF_SCOPE, missingDeliverables))
                .isPresent();

        var malformedDeliverables = mapper.readTree("""
                {"message_quote":"Add an admin page","related_deliverables":{"name":"landing page"}}
                """);
        assertThat(validator.missingEvidenceQuestion(FindingType.OUT_OF_SCOPE, malformedDeliverables))
                .isEmpty();
        assertThatThrownBy(() ->
                validator.validate(FindingType.OUT_OF_SCOPE, malformedDeliverables, new BigDecimal("0.8")))
                .isInstanceOf(EvidenceValidationException.class);
    }

    @Test
    void rejectsInvalidEvidenceAcrossAllFiveConcreteFindingTypes() throws Exception {
        // out_of_scope: empty related_deliverables / missing message_quote
        var badOutOfScope = mapper.readTree("""
                {"message_quote":"Add admin dashboard","related_deliverables":[]}
                """);
        assertThatThrownBy(() -> validator.validate(FindingType.OUT_OF_SCOPE, badOutOfScope, new BigDecimal("0.8")))
                .isInstanceOf(EvidenceValidationException.class);

        // revision_overage: missing message_quote
        var badRevision = mapper.readTree("""
                {"message_quote":" ","revision_limit":2,"revisions_used":3}
                """);
        assertThatThrownBy(() -> validator.validate(FindingType.REVISION_OVERAGE, badRevision, new BigDecimal("0.8")))
                .isInstanceOf(EvidenceValidationException.class);

        // late_payment: invalid date format
        var badLatePayment = mapper.readTree("""
                {"payment_milestone":{"status":"UNPAID","due_date":"20-12-2026"},"current_date":"2026-12-22"}
                """);
        assertThatThrownBy(() -> validator.validate(FindingType.LATE_PAYMENT, badLatePayment, new BigDecimal("0.9")))
                .isInstanceOf(EvidenceValidationException.class);

        // deadline_shift: zero estimated_day_shift or empty deadline_item
        var zeroShift = mapper.readTree("""
                {"deadline_item":"2027-01-15","request_source":"Client chat","estimated_day_shift":0}
                """);
        assertThatThrownBy(() -> validator.validate(FindingType.DEADLINE_SHIFT, zeroShift, new BigDecimal("0.85")))
                .isInstanceOf(EvidenceValidationException.class);

        // implicit_commitment: missing freelancer_message_quote
        var badImplicit = mapper.readTree("""
                {"freelancer_message_quote":"","client_request_quote":"Can you add a blog too?"}
                """);
        assertThatThrownBy(() -> validator.validate(FindingType.IMPLICIT_COMMITMENT, badImplicit, new BigDecimal("0.8")))
                .isInstanceOf(EvidenceValidationException.class);

        // low confidence must not be accepted as a concrete finding type
        var validImplicit = mapper.readTree("""
                {"freelancer_message_quote":"Sure, I can include that","client_request_quote":"Can you add a blog too?"}
                """);
        assertThat(validator.validate(FindingType.IMPLICIT_COMMITMENT, validImplicit, new BigDecimal("0.85")))
                .isEqualTo(EvidenceType.IMPLICIT_COMMITMENT);
        assertThatThrownBy(() -> validator.validate(FindingType.IMPLICIT_COMMITMENT, validImplicit, new BigDecimal("0.65")))
                .isInstanceOf(EvidenceValidationException.class);
    }
}
