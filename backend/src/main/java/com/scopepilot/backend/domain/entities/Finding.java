package com.scopepilot.backend.domain.entities;

import com.scopepilot.backend.domain.enums.EvidenceType;
import com.scopepilot.backend.domain.enums.FindingStatus;
import com.scopepilot.backend.domain.enums.FindingType;
import com.scopepilot.backend.domain.enums.ResolvedStrategy;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;

@Entity
@Table(name = "findings")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Finding {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private FindingType type;

    @Enumerated(EnumType.STRING)
    @Column(name = "evidence_type")
    private EvidenceType evidenceType;

    // Schema-validated JSON; untrusted chat/contract text is stored only as quoted data.
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "evidence_payload", columnDefinition = "JSON")
    private String evidencePayload;

    @Column(nullable = false, precision = 4, scale = 3)
    private BigDecimal confidence;

    @Column(name = "estimated_hours", precision = 8, scale = 2)
    private BigDecimal estimatedHours;

    @Column(name = "estimated_cost", precision = 14, scale = 2)
    private BigDecimal estimatedCost;

    @Column(name = "deadline_shift_days", nullable = false)
    private Integer deadlineShiftDays;

    @Enumerated(EnumType.STRING)
    @Column(name = "resolved_strategy")
    private ResolvedStrategy resolvedStrategy;

    @Enumerated(EnumType.STRING)
    @Column(name = "commitment_response_option")
    private ResolvedStrategy commitmentResponseOption;

    @Column(name = "first_crossing_message_id")
    private Long firstCrossingMessageId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "evidence_message_ids", columnDefinition = "JSON")
    private String evidenceMessageIds;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private FindingStatus status;
}
