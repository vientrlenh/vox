package com.sep.vox.application.exception;

import com.sep.vox.domain.message.Localizable;
import com.sep.vox.domain.message.MessageKey;

public class ServiceUnavailableException extends RuntimeException implements Localizable {
    private static final Object[] NO_ARGS = new Object[0];

    private final transient MessageKey messageKey;
    private final transient Object[] messageArgs;

    public ServiceUnavailableException(MessageKey key, Object... args) {
        super(key.key());
        this.messageKey = key;
        this.messageArgs = args == null ? NO_ARGS : args.clone();
    }

    @Deprecated(forRemoval = true)
    public ServiceUnavailableException(String message) {
        super(message);
        this.messageKey = null;
        this.messageArgs = NO_ARGS;
    }

    @Override
    public MessageKey messageKey() {
        return messageKey;
    }

    @Override
    public Object[] messageArgs() {
        return messageArgs.clone();
    }
}
