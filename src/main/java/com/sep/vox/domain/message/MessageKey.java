package com.sep.vox.domain.message;

import java.util.regex.Pattern;

public record MessageKey(String key) {
    private static final Pattern LOWERCASE_DOTTED_KEY = Pattern.compile("[a-z0-9.-]+");

    public MessageKey {
        if (key == null || !LOWERCASE_DOTTED_KEY.matcher(key).matches()) {
            throw new IllegalArgumentException("A message key must be non-blank lowercase letters, digits, dots and hyphens");
        }
    }
}
