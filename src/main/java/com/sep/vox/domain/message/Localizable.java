package com.sep.vox.domain.message;

public interface Localizable {
    MessageKey messageKey();

    Object[] messageArgs();
}
