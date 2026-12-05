package com.sep.vox.domain.model.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class PreferredLanguageTests {

    @Test
    @DisplayName("code returns the lowercase two-letter code")
    void code_returns_the_lowercase_code() {
        assertThat(PreferredLanguage.EN.code()).isEqualTo("en");
        assertThat(PreferredLanguage.VI.code()).isEqualTo("vi");
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "EN", "En"})
    @DisplayName("fromCode accepts any case variant of en")
    void fromCode_accepts_case_variants_of_en(String code) {
        assertThat(PreferredLanguage.fromCode(code)).isEqualTo(PreferredLanguage.EN);
    }

    @ParameterizedTest
    @ValueSource(strings = {"vi", "VI", "Vi"})
    @DisplayName("fromCode accepts any case variant of vi")
    void fromCode_accepts_case_variants_of_vi(String code) {
        assertThat(PreferredLanguage.fromCode(code)).isEqualTo(PreferredLanguage.VI);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  ", "fr", " vi", "vi ", " en", "en "})
    @DisplayName("fromCode rejects null, blank, unsupported and whitespace-padded codes")
    void fromCode_rejects_invalid_codes(String code) {
        assertThatThrownBy(() -> PreferredLanguage.fromCode(code))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
