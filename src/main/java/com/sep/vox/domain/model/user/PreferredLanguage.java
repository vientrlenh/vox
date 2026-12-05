package com.sep.vox.domain.model.user;

import java.util.Arrays;

public enum PreferredLanguage {
    EN("en"),
    VI("vi");

    private final String code;

    PreferredLanguage(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }

    /**
     * Case-insensitive, no trimming.
     *
     * @throws IllegalArgumentException if null, blank or not a supported code
     */
    public static PreferredLanguage fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Preferred language code must not be null");
        }
        return Arrays.stream(values())
                .filter(language -> language.code.equalsIgnoreCase(code))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unsupported preferred language code: " + code));
    }
}
