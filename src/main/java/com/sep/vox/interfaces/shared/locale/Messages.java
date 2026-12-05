package com.sep.vox.interfaces.shared.locale;

import java.util.Locale;

import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;

import com.sep.vox.domain.message.CommonMessages;
import com.sep.vox.domain.message.Localizable;
import com.sep.vox.domain.message.MessageKey;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
public class Messages {
    private final MessageSource messageSource;

    public String get(MessageKey key, Object... args) {
        return get(LocaleContextHolder.getLocale(), key, args);
    }

    public String get(Locale locale, MessageKey key, Object... args) {
        return messageSource.getMessage(key.key(), args, locale);
    }

    public String of(Throwable error) {
        if (error instanceof Localizable localizable) {
            return fromLocalizable(error, localizable);
        }
        return genericAfterLogging(error);
    }

    private String fromLocalizable(Throwable error, Localizable localizable) {
        if (localizable.messageKey() == null) {
            return error.getMessage();
        }
        return get(localizable.messageKey(), localizable.messageArgs());
    }

    private String genericAfterLogging(Throwable error) {
        log.warn("Unlocalised error replaced by the generic message", error);
        return get(CommonMessages.INTERNAL);
    }
}
