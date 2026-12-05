package com.sep.vox.support;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import org.springframework.context.support.ResourceBundleMessageSource;

import com.sep.vox.domain.message.MessageKey;

public final class MessageTestSupport {
    public static final Locale ENGLISH = Locale.ENGLISH;
    public static final Locale VIETNAMESE = Locale.forLanguageTag("vi");

    private static final ResourceBundleMessageSource REAL_BUNDLES = realBundles();

    private MessageTestSupport() {
    }

    public static ResourceBundleMessageSource realBundles() {
        ResourceBundleMessageSource source = new ResourceBundleMessageSource();
        source.setBasename("messages");
        source.setDefaultEncoding("UTF-8");
        source.setFallbackToSystemLocale(false);
        source.setUseCodeAsDefaultMessage(false);
        source.setAlwaysUseMessageFormat(true);
        return source;
    }

    public static String text(MessageKey key, Locale locale, Object... args) {
        return REAL_BUNDLES.getMessage(key.key(), args, locale);
    }

    public static void assertLocalised(Consumer<Locale> assertionBlock) {
        List.of(ENGLISH, VIETNAMESE).forEach(assertionBlock);
    }
}
