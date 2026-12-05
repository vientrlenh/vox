package com.sep.vox.domain.message;

public class LocalizedIllegalArgumentException extends IllegalArgumentException implements Localizable {
    private final transient MessageKey messageKey;
    private final transient Object[] messageArgs;

    public LocalizedIllegalArgumentException(MessageKey key, Object... args) {
        super(key.key());
        this.messageKey = key;
        this.messageArgs = args == null ? new Object[0] : args.clone();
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
