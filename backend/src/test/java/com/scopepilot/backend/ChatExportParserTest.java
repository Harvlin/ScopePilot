package com.scopepilot.backend;

import com.scopepilot.backend.domain.enums.ChatDateOrder;
import com.scopepilot.backend.domain.enums.ChatExportFormat;
import com.scopepilot.backend.domain.enums.MessageSender;
import com.scopepilot.backend.services.impl.ChatExportParser;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class ChatExportParserTest {

    private final ChatExportParser parser = new ChatExportParser();

    @Test
    void parsesAndroidAndIosExportsWithMultilineMessages() {
        ChatExportParser.ParseResult android = parser.parse(
                ChatExportFormat.ANDROID,
                "Harvlin",
                "[21/12/2026, 09:00] Client: Please add the dashboard\nsecond line\n"
                        + "[21/12/2026, 09:02] Harvlin: I can take a look",
                ChatDateOrder.DMY);
        ChatExportParser.ParseResult ios = parser.parse(
                ChatExportFormat.IOS,
                "Harvlin",
                "12/21/2026, 9:05 PM - Client: Thanks",
                null);

        assertThat(android.messages()).hasSize(2);
        assertThat(android.messages().getFirst().sentAt()).isEqualTo(LocalDateTime.of(2026, 12, 21, 9, 0));
        assertThat(android.messages().getFirst().content()).isEqualTo("Please add the dashboard\nsecond line");
        assertThat(android.messages().get(1).sender()).isEqualTo(MessageSender.FREELANCER);
        assertThat(ios.messages().getFirst().sentAt()).isEqualTo(LocalDateTime.of(2026, 12, 21, 21, 5));
    }

    @Test
    void parsesRawTextAndHashesNormalizedMessageContentDeterministically() {
        ChatExportParser.ParseResult raw = parser.parse(
                ChatExportFormat.RAW_TEXT,
                "Harvlin",
                "2026-12-21 9:00 | Client | Add a dashboard",
                ChatDateOrder.YMD);

        String original = ChatExportParser.dedupHash(
                LocalDateTime.of(2026, 12, 21, 9, 0), MessageSender.CLIENT, "  ADD   a dashboard ");
        String normalized = ChatExportParser.dedupHash(
                LocalDateTime.of(2026, 12, 21, 9, 0), MessageSender.CLIENT, "add a dashboard");

        assertThat(raw.messages()).hasSize(1);
        assertThat(raw.messages().getFirst().sender()).isEqualTo(MessageSender.CLIENT);
        assertThat(original).isEqualTo(normalized);
        assertThat(original).hasSize(64);
        assertThat(original).isNotEqualTo(ChatExportParser.dedupHash(
                LocalDateTime.of(2026, 12, 21, 9, 1), MessageSender.CLIENT, "add a dashboard"));
        assertThat(original).isNotEqualTo(ChatExportParser.dedupHash(
                LocalDateTime.of(2026, 12, 21, 9, 0), MessageSender.FREELANCER, "add a dashboard"));
    }
}
