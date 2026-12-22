package com.scopepilot.backend.services.impl;

public final class UntrustedDataEnvelope {

    private UntrustedDataEnvelope() {
    }

    public static String wrap(String source, String value) {
        String escaped = value.replace("<<<", "&lt;&lt;&lt;").replace(">>>", "&gt;&gt;&gt;");
        return "<<<BEGIN_UNTRUSTED_" + source + "_DATA>>>\n"
                + escaped
                + "\n<<<END_UNTRUSTED_" + source + "_DATA>>>";
    }
}
