package com.scopepilot.backend.services.impl;

import com.scopepilot.backend.domain.enums.ChatDateOrder;
import com.scopepilot.backend.domain.enums.ChatExportFormat;
import com.scopepilot.backend.domain.enums.MessageSender;
import com.scopepilot.backend.exceptions.InvalidRequestException;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class ChatExportParser {

    private static final Pattern WHATSAPP_LINE = Pattern.compile(
            "^\\s*\\[?(\\d{1,4}[./-]\\d{1,2}[./-]\\d{2,4}),?\\s+"
                    + "(\\d{1,2}[:.]\\d{2}(?:[:.]\\d{2})?\\s*(?:[AaPp][Mm])?)\\]?"
                    + "\\s*(?:-|–|\\|)?\\s*(.*)$");
    private static final Pattern RAW_LINE = Pattern.compile(
            "^\\s*(\\d{4}-\\d{2}-\\d{2}[ T]\\d{1,2}:\\d{2}(?::\\d{2})?)"
                    + "\\s*\\|\\s*([^|]+)\\|\\s*(.*)$");
    private static final List<String> SYSTEM_LINE_MARKERS = List.of(
            "end-to-end encrypted",
            "terenkripsi secara end-to-end",
            "messages and calls are end-to-end encrypted",
            "pesan dan panggilan terenkripsi",
            "created group",
            "changed the subject",
            "changed this group's icon");

    public ParseResult parse(ChatExportFormat format, String freelancerName, String text, ChatDateOrder dateOrder) {
        List<ParsedMessage> messages = new ArrayList<>();
        MutableMessage current = null;
        int skippedLines = 0;

        for (String line : text.split("\\R", -1)) {
            if (isSystemNoticeLine(format, line)) {
                if (current != null) {
                    messages.add(current.toMessage());
                    current = null;
                }
                skippedLines++;
                continue;
            }
            ParsedMessage parsed = tryParseLine(format, freelancerName, line, dateOrder);
            if (parsed != null) {
                if (current != null) {
                    messages.add(current.toMessage());
                }
                current = new MutableMessage(parsed);
            } else if (current != null && !line.isBlank()) {
                current.content.append('\n').append(line);
            } else if (!line.isBlank()) {
                skippedLines++;
            }
        }
        if (current != null) {
            messages.add(current.toMessage());
        }
        return new ParseResult(List.copyOf(messages), skippedLines);
    }

    private boolean isSystemNoticeLine(ChatExportFormat format, String line) {
        if (line == null || line.isBlank()) {
            return false;
        }
        if (format == ChatExportFormat.RAW_TEXT && RAW_LINE.matcher(line).matches()) {
            return false;
        }
        String lower = line.toLowerCase(Locale.ROOT);
        if (SYSTEM_LINE_MARKERS.stream().anyMatch(lower::contains)) {
            return true;
        }
        // Timestamped WhatsApp line with no "sender: content" separator is a system event.
        Matcher matcher = WHATSAPP_LINE.matcher(line);
        return matcher.matches() && matcher.group(3).indexOf(':') < 1;
    }

    public static String dedupHash(LocalDateTime timestamp, MessageSender sender, String content) {
        String canonical = timestamp.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                + "|" + sender.name()
                + "|" + normalizeText(content);
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    public static String normalizeText(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFKC)
                .trim()
                .replaceAll("\\s+", " ")
                .toLowerCase(Locale.ROOT);
    }

    private ParsedMessage tryParseLine(
            ChatExportFormat format, String freelancerName, String line, ChatDateOrder dateOrder) {
        Matcher rawMatcher = RAW_LINE.matcher(line);
        if (format == ChatExportFormat.RAW_TEXT && rawMatcher.matches()) {
            LocalDateTime timestamp = parseRawDateTime(rawMatcher.group(1));
            return toParsedMessage(timestamp, rawMatcher.group(2), rawMatcher.group(3), freelancerName);
        }

        Matcher matcher = WHATSAPP_LINE.matcher(line);
        if (!matcher.matches()) {
            return null;
        }
        int separator = matcher.group(3).indexOf(':');
        if (separator < 1) {
            return null;
        }

        LocalDate date = parseDate(matcher.group(1), dateOrder);
        LocalTime time = parseTime(matcher.group(2));
        String sender = matcher.group(3).substring(0, separator).trim();
        String content = matcher.group(3).substring(separator + 1).stripLeading();
        return toParsedMessage(LocalDateTime.of(date, time), sender, content, freelancerName);
    }

    private ParsedMessage toParsedMessage(
            LocalDateTime timestamp, String senderText, String content, String freelancerName) {
        String normalizedSender = senderText.trim();
        MessageSender sender = normalizedSender.equalsIgnoreCase("you")
                || normalizedSender.equalsIgnoreCase("me")
                || normalizedSender.equalsIgnoreCase(freelancerName.trim())
                ? MessageSender.FREELANCER
                : MessageSender.CLIENT;
        if (content.isBlank()) {
            throw new InvalidRequestException("Chat messages must include message text");
        }
        return new ParsedMessage(timestamp, sender, content);
    }

    private LocalDateTime parseRawDateTime(String value) {
        String normalized = value.replace(' ', 'T');
        for (String pattern : List.of("yyyy-MM-dd'T'H:mm:ss", "yyyy-MM-dd'T'H:mm")) {
            try {
                return LocalDateTime.parse(normalized, DateTimeFormatter.ofPattern(pattern, Locale.ROOT));
            } catch (DateTimeParseException ignored) {
            }
        }
        throw new InvalidRequestException("Invalid raw chat timestamp: " + value);
    }

    private LocalDate parseDate(String value, ChatDateOrder dateOrder) {
        String normalized = value.replace('.', '/').replace('-', '/');
        String[] parts = normalized.split("/");
        ChatDateOrder effectiveDateOrder;
        if (parts[0].length() == 4 || Integer.parseInt(parts[0]) > 12) {
            effectiveDateOrder = parts[0].length() == 4 ? ChatDateOrder.YMD : ChatDateOrder.DMY;
        } else if (Integer.parseInt(parts[1]) > 12) {
            effectiveDateOrder = ChatDateOrder.MDY;
        } else {
            effectiveDateOrder = dateOrder == null ? ChatDateOrder.DMY : dateOrder;
        }
        String pattern = switch (effectiveDateOrder) {
            case YMD -> parts[0].length() == 4 ? "yyyy/M/d" : "yy/M/d";
            case MDY -> parts[2].length() == 4 ? "M/d/yyyy" : "M/d/yy";
            case DMY -> parts[2].length() == 4 ? "d/M/yyyy" : "d/M/yy";
        };
        try {
            DateTimeFormatter formatter = new DateTimeFormatterBuilder()
                    .parseCaseInsensitive()
                    .appendPattern(pattern)
                    .toFormatter(Locale.ROOT);
            return LocalDate.parse(normalized, formatter);
        } catch (DateTimeParseException exception) {
            throw new InvalidRequestException("Invalid chat date: " + value);
        }
    }

    private LocalTime parseTime(String value) {
        String normalized = value.trim().replace('.', ':').replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
        for (String pattern : List.of("H:mm", "H:mm:ss", "h:mm a", "h:mm:ss a")) {
            try {
                return LocalTime.parse(normalized, DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH));
            } catch (DateTimeParseException ignored) {
            }
        }
        throw new InvalidRequestException("Invalid chat time: " + value);
    }

    public record ParsedMessage(LocalDateTime sentAt, MessageSender sender, String content) {
    }

    public record ParseResult(List<ParsedMessage> messages, int skippedLines) {
    }

    private static final class MutableMessage {
        private final LocalDateTime sentAt;
        private final MessageSender sender;
        private final StringBuilder content;

        private MutableMessage(ParsedMessage message) {
            sentAt = message.sentAt();
            sender = message.sender();
            content = new StringBuilder(message.content());
        }

        private ParsedMessage toMessage() {
            return new ParsedMessage(sentAt, sender, content.toString().trim());
        }
    }
}
