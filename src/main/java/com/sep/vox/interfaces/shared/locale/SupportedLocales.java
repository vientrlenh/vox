package com.sep.vox.interfaces.shared.locale;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

public final class SupportedLocales {

    public static final Locale ENGLISH = Locale.ENGLISH;
    public static final Locale VIETNAMESE = Locale.forLanguageTag("vi");
    public static final Locale DEFAULT = ENGLISH;

    private SupportedLocales() {
    }

    /** "en" or "vi" exactly; anything else empty. */
    public static Optional<Locale> fromCode(String code) {
        if (ENGLISH.getLanguage().equals(code)) {
            return Optional.of(ENGLISH);
        }
        if (VIETNAMESE.getLanguage().equals(code)) {
            return Optional.of(VIETNAMESE);
        }
        return Optional.empty();
    }

    /** First supported range in quality order; null, blank, wildcard, unsupported or malformed gives empty. */
    public static Optional<Locale> fromAcceptLanguage(String headerValue) {
        if (headerValue == null || headerValue.isBlank()) {
            return Optional.empty();
        }
        try {
            return firstSupported(Locale.LanguageRange.parse(headerValue));
        } catch (IllegalArgumentException malformedHeader) {
            return Optional.empty();
        }
    }

    private static Optional<Locale> firstSupported(List<Locale.LanguageRange> ranges) {
        return ranges.stream()
                .filter(range -> range.getWeight() > 0)
                .map(range -> baseLanguage(range.getRange()))
                .flatMap(language -> fromCode(language).stream())
                .findFirst();
    }

    private static String baseLanguage(String range) {
        int separator = range.indexOf('-');
        return separator < 0 ? range : range.substring(0, separator);
    }
}
