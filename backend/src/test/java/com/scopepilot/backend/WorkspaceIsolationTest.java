package com.scopepilot.backend;

import com.scopepilot.backend.config.WorkspaceKeyResolver;
import com.scopepilot.backend.controllers.DemoController;
import com.scopepilot.backend.controllers.ProjectController;
import com.scopepilot.backend.domain.dto.ProjectCreateRequest;
import com.scopepilot.backend.domain.entities.Project;
import com.scopepilot.backend.domain.enums.ProjectStatus;
import com.scopepilot.backend.exceptions.InvalidRequestException;
import com.scopepilot.backend.exceptions.ResourceNotFoundException;
import com.scopepilot.backend.mappers.AgreementItemMapperImpl;
import com.scopepilot.backend.mappers.MessageMapperImpl;
import com.scopepilot.backend.mappers.PaymentMilestoneMapperImpl;
import com.scopepilot.backend.mappers.ProjectMapperImpl;
import com.scopepilot.backend.mappers.RateCardItemMapperImpl;
import com.scopepilot.backend.mappers.ReminderMapperImpl;
import com.scopepilot.backend.repositories.AgreementItemRepository;
import com.scopepilot.backend.repositories.MessageRepository;
import com.scopepilot.backend.repositories.PaymentMilestoneRepository;
import com.scopepilot.backend.repositories.ProjectRepository;
import com.scopepilot.backend.repositories.RateCardItemRepository;
import com.scopepilot.backend.repositories.ReminderRepository;
import com.scopepilot.backend.services.impl.AgreementExtractor;
import com.scopepilot.backend.services.impl.ChatExportParser;
import com.scopepilot.backend.services.impl.DemoSeedServiceImpl;
import com.scopepilot.backend.services.impl.PdfTextExtractor;
import com.scopepilot.backend.services.impl.ProjectCascadeDeleter;
import com.scopepilot.backend.services.impl.ProjectIngestionServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WorkspaceIsolationTest {

    @Test
    void resolverDefaultsBlankHeadersAndRejectsInvalidKeys() {
        assertThat(WorkspaceKeyResolver.resolve(null)).isEqualTo("default");
        assertThat(WorkspaceKeyResolver.resolve("   ")).isEqualTo("default");
        assertThat(WorkspaceKeyResolver.resolve("  visitor-abc  ")).isEqualTo("visitor-abc");
        assertThatThrownBy(() -> WorkspaceKeyResolver.resolve("has space"))
                .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> WorkspaceKeyResolver.resolve("a".repeat(129)))
                .isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void visitorWorkspaceIsolationCoversListGetCreateDeleteSeedAndReset() {
        List<Project> store = new ArrayList<>();
        AtomicLong ids = new AtomicLong(1);

        ProjectRepository projectRepo = mock(ProjectRepository.class);
        when(projectRepo.save(any(Project.class))).thenAnswer(inv -> {
            Project p = inv.getArgument(0);
            if (p.getId() == null) {
                p.setId(ids.getAndIncrement());
                store.add(p);
            }
            return p;
        });
        when(projectRepo.findByOwnerKeyOrderByIdAsc(anyString())).thenAnswer(inv -> {
            String key = inv.getArgument(0);
            return store.stream().filter(p -> key.equals(p.getOwnerKey())).toList();
        });
        when(projectRepo.findByIdAndOwnerKey(any(Long.class), anyString())).thenAnswer(inv -> {
            Long id = inv.getArgument(0);
            String key = inv.getArgument(1);
            return store.stream().filter(p -> p.getId().equals(id) && key.equals(p.getOwnerKey())).findFirst();
        });
        when(projectRepo.findByOwnerKeyAndDemoKey(anyString(), anyString())).thenAnswer(inv -> {
            String key = inv.getArgument(0);
            String demoKey = inv.getArgument(1);
            return store.stream()
                    .filter(p -> key.equals(p.getOwnerKey()) && demoKey.equals(p.getDemoKey()))
                    .findFirst();
        });
        when(projectRepo.findByOwnerKeyAndDemoTrue(anyString())).thenAnswer(inv -> {
            String key = inv.getArgument(0);
            return store.stream()
                    .filter(p -> key.equals(p.getOwnerKey()) && p.isDemo())
                    .toList();
        });

        ProjectCascadeDeleter deleter = mock(ProjectCascadeDeleter.class);
        org.mockito.Mockito.doAnswer(inv -> {
            Project target = inv.getArgument(0);
            store.removeIf(p -> p.getId().equals(target.getId()));
            return null;
        }).when(deleter).deleteProjectAndChildren(any(Project.class));

        RateCardItemRepository rateCardRepo = mock(RateCardItemRepository.class);
        AgreementItemRepository agreementRepo = mock(AgreementItemRepository.class);
        PaymentMilestoneRepository milestoneRepo = mock(PaymentMilestoneRepository.class);
        MessageRepository messageRepo = mock(MessageRepository.class);
        ReminderRepository reminderRepo = mock(ReminderRepository.class);

        var ingestionService = new ProjectIngestionServiceImpl(
                projectRepo, agreementRepo, milestoneRepo, messageRepo, rateCardRepo, reminderRepo,
                new ProjectMapperImpl(), new AgreementItemMapperImpl(), new PaymentMilestoneMapperImpl(),
                new MessageMapperImpl(), new RateCardItemMapperImpl(), new ReminderMapperImpl(),
                new ChatExportParser(), new PdfTextExtractor(), new AgreementExtractor(), deleter);
        var demoService = new DemoSeedServiceImpl(
                projectRepo, rateCardRepo, agreementRepo, milestoneRepo, messageRepo,
                new ProjectMapperImpl(), new RateCardItemMapperImpl(),
                new AgreementItemMapperImpl(), new PaymentMilestoneMapperImpl(), deleter);

        var projectController = new ProjectController(ingestionService);
        var demoController = new DemoController(demoService);

        // Visitor A creates a project and seeds coffee-shop demo
        var createdA = projectController.createProject(
                new ProjectCreateRequest("Visitor A App", "Client A", new BigDecimal("100000")),
                "visitor-a");
        assertThat(createdA.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        Long projectAId = createdA.getBody().id();
        var seedA = demoController.seed("visitor-a");
        assertThat(seedA.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        // Visitor B seeds their own coffee-shop demo with the same demo_key under ownerKey = "visitor-b"
        var seedB = demoController.seed("visitor-b");
        assertThat(seedB.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(seedB.getBody().project().id()).isNotEqualTo(seedA.getBody().project().id());

        // List isolation
        assertThat(projectController.listProjects("visitor-a")).hasSize(2);
        assertThat(projectController.listProjects("visitor-b")).hasSize(1);
        assertThat(projectController.listProjects(null)).isEmpty();

        // Get isolation: Visitor B cannot read Visitor A's project
        assertThatThrownBy(() -> projectController.getProject(projectAId, "visitor-b"))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThat(projectController.getProject(projectAId, "visitor-a").name()).isEqualTo("Visitor A App");

        // Delete isolation: Visitor B cannot delete Visitor A's project
        assertThatThrownBy(() -> projectController.deleteProject(projectAId, "visitor-b"))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThat(store.stream().anyMatch(p -> p.getId().equals(projectAId))).isTrue();

        // Reset isolation: Visitor B resetting demos leaves Visitor A's custom + demo projects untouched
        var resetB = demoController.reset("visitor-b");
        assertThat(resetB.projects()).hasSize(3);
        assertThat(projectController.listProjects("visitor-a")).hasSize(2);
        assertThat(projectController.listProjects("visitor-b")).hasSize(3);
        verify(deleter, never()).deleteProjectAndChildren(
                store.stream().filter(p -> p.getId().equals(projectAId)).findFirst().orElseThrow());

        // Visitor A can delete their own project
        var deletedA = projectController.deleteProject(projectAId, "visitor-a");
        assertThat(deletedA.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(store.stream().anyMatch(p -> p.getId().equals(projectAId))).isFalse();
    }
}
