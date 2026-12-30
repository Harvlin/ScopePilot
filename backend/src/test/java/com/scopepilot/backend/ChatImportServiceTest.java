package com.scopepilot.backend;

import com.scopepilot.backend.domain.dto.ChatImportRequest;
import com.scopepilot.backend.domain.entities.Message;
import com.scopepilot.backend.domain.entities.Project;
import com.scopepilot.backend.domain.enums.ChatDateOrder;
import com.scopepilot.backend.domain.enums.ChatExportFormat;
import com.scopepilot.backend.mappers.AgreementItemMapperImpl;
import com.scopepilot.backend.mappers.MessageMapperImpl;
import com.scopepilot.backend.mappers.PaymentMilestoneMapperImpl;
import com.scopepilot.backend.repositories.AgreementItemRepository;
import com.scopepilot.backend.repositories.MessageRepository;
import com.scopepilot.backend.repositories.PaymentMilestoneRepository;
import com.scopepilot.backend.repositories.ProjectRepository;
import com.scopepilot.backend.services.impl.ChatExportParser;
import com.scopepilot.backend.services.impl.ProjectIngestionServiceImpl;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ChatImportServiceTest {

    @Test
    void deduplicatesWithinSingleBatchAndAcrossReimports() {
        ProjectRepository projectRepo = mock(ProjectRepository.class);
        MessageRepository messageRepo = mock(MessageRepository.class);
        Project project = Project.builder().id(1L).name("Coffee Shop").clientName("Toko Kopi").build();
        when(projectRepo.findById(1L)).thenReturn(Optional.of(project));

        Set<String> persistedHashes = new HashSet<>();
        AtomicLong ids = new AtomicLong(1);
        when(messageRepo.existsByProjectIdAndDedupHash(eq(1L), anyString()))
                .thenAnswer(inv -> persistedHashes.contains(inv.<String>getArgument(1)));
        when(messageRepo.save(any(Message.class))).thenAnswer(inv -> {
            Message msg = inv.getArgument(0);
            msg.setId(ids.getAndIncrement());
            persistedHashes.add(msg.getDedupHash());
            return msg;
        });

        var service = new ProjectIngestionServiceImpl(
                projectRepo,
                mock(AgreementItemRepository.class),
                mock(PaymentMilestoneRepository.class),
                messageRepo,
                new AgreementItemMapperImpl(),
                new PaymentMilestoneMapperImpl(),
                new MessageMapperImpl(),
                new ChatExportParser());

        String chatText = """
                [21/12/2026, 09:00] Client: Please add a dashboard
                [21/12/2026, 09:00] Client:   please ADD a   dashboard
                [21/12/2026, 09:05] Harvlin: Sure, let me check
                """;
        var first = service.importChat(1L, new ChatImportRequest(
                ChatExportFormat.ANDROID, "Harvlin", chatText, "whatsapp-export", ChatDateOrder.DMY));

        assertThat(first.parsedCount()).isEqualTo(3);
        assertThat(first.insertedCount()).isEqualTo(2);
        assertThat(first.duplicateCount()).isEqualTo(1);
        assertThat(persistedHashes).hasSize(2);

        var second = service.importChat(1L, new ChatImportRequest(
                ChatExportFormat.ANDROID, "Harvlin", chatText, "whatsapp-export", ChatDateOrder.DMY));

        assertThat(second.parsedCount()).isEqualTo(3);
        assertThat(second.insertedCount()).isEqualTo(0);
        assertThat(second.duplicateCount()).isEqualTo(3);
    }
}
