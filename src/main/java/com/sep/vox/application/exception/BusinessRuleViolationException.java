package com.sep.vox.application.exception;

import com.sep.vox.domain.message.Localizable;
import com.sep.vox.domain.message.MessageKey;

/**
 * Thrown when a valid request is refused because a business rule forbids it, for example an exhausted quota,
 * a plan limit or a missing wallet draw confirmation. It is not a bad request (use
 * {@link IllegalArgumentException}) and not an internal fault (use {@link IllegalStateException}).
 */
public class BusinessRuleViolationException extends RuntimeException implements Localizable {
    private static final Object[] NO_ARGS = new Object[0];

    private final transient MessageKey messageKey;
    private final transient Object[] messageArgs;

    public BusinessRuleViolationException(MessageKey key, Object... args) {
        super(key.key());
        this.messageKey = key;
        this.messageArgs = args == null ? NO_ARGS : args.clone();
    }

    @Deprecated(forRemoval = true)
    public BusinessRuleViolationException(String message) {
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
