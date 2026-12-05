package com.sep.vox.domain.message;

public final class AuthMessages {
    public static final MessageKey CREDENTIALS_INVALID = new MessageKey("auth.credentials.invalid");
    public static final MessageKey USER_DISABLED = new MessageKey("auth.user.disabled");

    private AuthMessages() {
    }
}
