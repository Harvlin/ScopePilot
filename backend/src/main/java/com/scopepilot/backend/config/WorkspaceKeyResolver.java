package com.scopepilot.backend.config;

import com.scopepilot.backend.exceptions.InvalidRequestException;

public final class WorkspaceKeyResolver {

    public static final String HEADER_NAME = "X-Workspace-Key";
    public static final String DEFAULT_OWNER_KEY = "default";
    private static final int MAX_KEY_LENGTH = 128;

    private WorkspaceKeyResolver() {
    }

    public static String resolve(String rawHeader) {
        if (rawHeader == null || rawHeader.isBlank()) {
            return DEFAULT_OWNER_KEY;
        }
        String trimmed = rawHeader.trim();
        if (trimmed.length() > MAX_KEY_LENGTH) {
            throw new InvalidRequestException("X-Workspace-Key must not exceed " + MAX_KEY_LENGTH + " characters");
        }
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (Character.isWhitespace(c) || Character.isISOControl(c)) {
                throw new InvalidRequestException("X-Workspace-Key must not contain whitespace or control characters");
            }
        }
        return trimmed;
    }
}
