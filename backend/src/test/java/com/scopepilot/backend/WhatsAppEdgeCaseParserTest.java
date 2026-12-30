package com.scopepilot.backend;

import com.scopepilot.backend.domain.dto.ChatImportRequest;
import com.scopepilot.backend.domain.entities.Message;
import com.scopepilot.backend.domain.entities.Project;
import com.scopepilot.backend.domain.enums.ChatDateOrder;
import com.scopepilot.backend.domain.enums.ChatExportFormat;
import com.scopepilot.backend.domain.enums.MessageSender;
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

import java.time.LocalDateTime;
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

class WhatsAppEdgeCaseParserTest {

    private final ChatExportParser parser = new ChatExportParser();

    @Test
    void parsesIosDotTimestampsAndroidDashFormatMultilineAndSkipsSystemLines() {
        String mixedExport = """
                12/01/27, 14:22 - Messages and calls are end-to-end encrypted. No one outside of this chat, not even WhatsApp, can read or listen to them.
                [12/01/27, 14.22.05] Client: Halo kak
                Ini baris kedua dari pesan client
                12/01/27, 14:25 - Harvlin: Siap kak saya cek dulu
                12/01/27, 14:26 - Toko Kopi created group "Toko Kopi"
                12/01/27, 14:27 - Client: <Media omitted>
                [12/01/27, 14.28.10] Client: audio omitted
                [12/01/27, 14.29.00] Client: image omitted
                """;

        var result = parser.parse(ChatExportFormat.IOS, "Harvlin", mixedExport, ChatDateOrder.DMY);

        assertThat(result.skippedLines()).isEqualTo(2);
        assertThat(result.messages()).hasSize(5);

        assertThat(result.messages().get(0).sentAt()).isEqualTo(LocalDateTime.of(2027, 1, 12, 14, 22, 5));
        assertThat(result.messages().get(0).sender()).isEqualTo(MessageSender.CLIENT);
        assertThat(result.messages().get(0).content()).isEqualTo("Halo kak\nIni baris kedua dari pesan client");

        assertThat(result.messages().get(1).sentAt()).isEqualTo(LocalDateTime.of(2027, 1, 12, 14, 25));
        assertThat(result.messages().get(1).sender()).isEqualTo(MessageSender.FREELANCER);

        assertThat(result.messages().get(2).content()).isEqualTo("<Media omitted>");
        assertThat(result.messages().get(3).content()).isEqualTo("audio omitted");
        assertThat(result.messages().get(4).content()).isEqualTo("image omitted");
    }

    @Test
    void reimportingEdgeCaseExportProducesZeroDuplicates() {
        ProjectRepository projectRepo = mock(ProjectRepository.class);
        MessageRepository messageRepo = mock(MessageRepository.class);
        Project project = Project.builder().id(1L).name("Coffee Shop").clientName("Toko Kopi").build();
        when(projectRepo.findById(1L)).thenReturn(Optional.of(project));

        Set<String> hashes = new HashSet<>();
        AtomicLong ids = new AtomicLong(1);
        when(messageRepo.existsByProjectIdAndDedupHash(eq(1L), anyString()))
                .thenAnswer(inv -> hashes.contains(inv.<String>getArgument(1)));
        when(messageRepo.save(any(Message.class))).thenAnswer(inv -> {
            Message msg = inv.getArgument(0);
            msg.setId(ids.getAndIncrement());
            hashes.add(msg.getDedupHash());
            return msg;
        });

        var service = new ProjectIngestionServiceImpl(
                projectRepo, mock(AgreementItemRepository.class), mock(PaymentMilestoneRepository.class),
                messageRepo, new AgreementItemMapperImpl(), new PaymentMilestoneMapperImpl(),
                new MessageMapperImpl(), parser);

        String androidExport = """
                12/01/27, 14:22 - Messages and calls are end-to-end encrypted.
                12/01/27, 14:23 - Client: <Media omitted>
                12/01/27, 14:24 - Client: PTT-20270112-WA0001.opus (file attached)
                """;

        var first = service.importChat(1L, new ChatImportRequest(
                ChatExportFormat.ANDROID, "Harvlin", androidExport, "wa.txt", ChatDateOrder.DMY));
        assertThat(first.insertedCount()).isEqualTo(2);
        assertThat(first.skippedLineCount()).isEqualTo(1);

        var second = service.importChat(1L, new ChatImportRequest(
                ChatExportFormat.ANDROID, "Harvlin", androidExport, "wa.txt", ChatDateOrder.DMY));
        assertThat(second.insertedCount()).isEqualTo(0);
        assertThat(second.duplicateCount()).isEqualTo(2);
    }
}
