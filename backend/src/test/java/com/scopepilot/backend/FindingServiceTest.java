package com.scopepilot.backend;

import com.scopepilot.backend.domain.dto.FindingCreateRequest;
import com.scopepilot.backend.domain.entities.Finding;
import com.scopepilot.backend.domain.entities.Project;
import com.scopepilot.backend.domain.enums.FindingStatus;
import com.scopepilot.backend.domain.enums.FindingType;
import com.scopepilot.backend.mappers.FindingMapperImpl;
import com.scopepilot.backend.repositories.FindingRepository;
import com.scopepilot.backend.repositories.ProjectRepository;
import com.scopepilot.backend.services.impl.FindingServiceImpl;
import com.scopepilot.backend.services.impl.ImpactCalculator;
import com.scopepilot.backend.validators.FindingEvidenceValidator;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FindingServiceTest {

    @Test
    void acceptsExplicitAmbiguousFindingWithCandidateTypeAndQuestion() throws Exception {
        ProjectRepository projects = mock(ProjectRepository.class);
        FindingRepository findings = mock(FindingRepository.class);
        ObjectMapper objectMapper = new ObjectMapper();
        Project project = Project.builder().id(1L).hourlyRate(new BigDecimal("100000")).build();
        when(projects.findById(1L)).thenReturn(Optional.of(project));
        when(findings.save(any(Finding.class))).thenAnswer(invocation -> {
            Finding f = invocation.getArgument(0);
            f.setId(10L);
            return f;
        });

        var service = new FindingServiceImpl(
                projects,
                findings,
                new FindingEvidenceValidator(),
                new FindingMapperImpl(),
                objectMapper,
                mock(ImpactCalculator.class));

        var payload = objectMapper.readTree("""
                {"candidate_type":"OUT_OF_SCOPE","question":"Is the admin view included?"}
                """);
        var response = service.createFinding(1L, new FindingCreateRequest(
                FindingType.AMBIGUOUS, new BigDecimal("0.5"), payload));

        assertThat(response.requiresUserInput()).isTrue();
        assertThat(response.question()).isEqualTo("Is the admin view included?");
        assertThat(response.finding().type()).isEqualTo(FindingType.AMBIGUOUS);
        assertThat(response.finding().status()).isEqualTo(FindingStatus.OPEN);
        assertThat(response.disclaimer()).isEqualTo("Estimate only, not legal advice.");
    }
}
