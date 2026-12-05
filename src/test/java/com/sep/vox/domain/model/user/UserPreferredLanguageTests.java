package com.sep.vox.domain.model.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class UserPreferredLanguageTests {

    private static final String EMPTY_MESSAGE = "Preferred language must not be empty";

    @Test
    @DisplayName("a new user has no preferred language")
    void a_new_user_has_no_preferred_language() {
        assertThat(User.builder().build().getPreferredLanguage()).isNull();
    }

    @Test
    @DisplayName("the builder and setter carry the preferred language")
    void builder_and_setter_carry_the_preferred_language() {
        User user = User.builder().preferredLanguage(PreferredLanguage.EN).build();
        assertThat(user.getPreferredLanguage()).isEqualTo(PreferredLanguage.EN);

        user.setPreferredLanguage(PreferredLanguage.VI);
        assertThat(user.getPreferredLanguage()).isEqualTo(PreferredLanguage.VI);
    }

    @Test
    @DisplayName("changePreferredLanguage sets a non-null value")
    void changePreferredLanguage_sets_a_non_null_value() {
        User user = User.builder().build();

        user.changePreferredLanguage(PreferredLanguage.EN);

        assertThat(user.getPreferredLanguage()).isEqualTo(PreferredLanguage.EN);
    }

    @Test
    @DisplayName("changePreferredLanguage refuses null and keeps the saved value")
    void changePreferredLanguage_refuses_null_and_keeps_the_saved_value() {
        User user = User.builder().preferredLanguage(PreferredLanguage.VI).build();

        assertThatThrownBy(() -> user.changePreferredLanguage(null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(EMPTY_MESSAGE);
        assertThat(user.getPreferredLanguage()).isEqualTo(PreferredLanguage.VI);
    }

    @Test
    @DisplayName("changePreferredLanguage refuses null when no value was saved")
    void changePreferredLanguage_refuses_null_when_nothing_was_saved() {
        User user = User.builder().build();

        assertThatThrownBy(() -> user.changePreferredLanguage(null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(EMPTY_MESSAGE);
        assertThat(user.getPreferredLanguage()).isNull();
    }
}
