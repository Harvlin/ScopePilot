package com.scopepilot.backend.services.impl;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public final class PayloadHashCalculator {

    private PayloadHashCalculator() {
    }

    public static String sha256(String payload) {
        String safePayload = payload == null ? "" : payload;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(safePayload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
