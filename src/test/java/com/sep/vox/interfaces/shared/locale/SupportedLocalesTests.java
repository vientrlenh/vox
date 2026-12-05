package com.sep.vox.interfaces.shared.locale;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class SupportedLocalesTests {

    private static final Locale VI = Locale.forLanguageTag("vi");

    @Test
    @DisplayName("fromCode accepts exactly en and vi")
    void from_code_accepts_exactly_en_and_vi() {
        assertThat(SupportedLocales.fromCode("en")).isEqualTo(Optional.of(Locale.ENGLISH));
        assertThat(SupportedLocales.fromCode("vi")).isEqualTo(Optional.of(VI));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"fr", "EN", "Vi", " vi", "vi ", "vi-VN", ""})
    @DisplayName("fromCode rejects every other string")
    void from_code_rejects_every_other_string(String code) {
        assertThat(SupportedLocales.fromCode(code)).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"vi,vi", "vi-VN,vi", "en,en", "en-GB,en"})
    @DisplayName("regional tags map to their base language")
    void regional_tags_map_to_their_base_language(String header, String expectedLanguage) {
        assertThat(SupportedLocales.fromAcceptLanguage(header))
                .map(Locale::getLanguage)
                .contains(expectedLanguage);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "en;q=0.5, vi;q=0.9|vi",
            "vi;q=0.001|vi",
            "vi;q=0, en|en"})
    @DisplayName("quality order picks the highest-weighted supported language")
    void quality_order_picks_the_highest_weighted_supported_language(String header, String language) {
        assertThat(SupportedLocales.fromAcceptLanguage(header)).map(Locale::getLanguage).contains(language);
    }

    @Test
    @DisplayName("a range with q=0 is never chosen")
    void zero_quality_is_never_chosen() {
        assertThat(SupportedLocales.fromAcceptLanguage("vi;q=0")).isEmpty();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", "*", "fr", "fr-FR", ";;q=abc", "x-x-x-;;"})
    @DisplayName("absent, blank, wildcard, unsupported or malformed gives empty and never throws")
    void absent_blank_wildcard_unsupported_or_malformed_gives_empty(String header) {
        assertThat(SupportedLocales.fromAcceptLanguage(header)).isEmpty();
    }
}
