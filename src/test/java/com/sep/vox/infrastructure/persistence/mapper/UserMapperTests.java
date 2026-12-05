package com.sep.vox.infrastructure.persistence.mapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.sep.vox.domain.model.user.PreferredLanguage;
import com.sep.vox.domain.model.user.User;
import com.sep.vox.infrastructure.persistence.entity.user.UserJpaEntity;

class UserMapperTests {

    private static UserJpaEntity entityWith(String storedLanguage) {
        return UserJpaEntity.builder()
            .email("a@example.com")
            .passwordHash("hash")
            .phone("0900000000")
            .fullName("Test User")
            .dateOfBirth(LocalDate.of(2000, 1, 1))
            .status("ACTIVE")
            .preferredLanguage(storedLanguage)
            .build();
    }

    @Test
    @DisplayName("a stored NULL preferred language maps to null in the domain, never a default")
    void stored_null_maps_to_null_in_domain() {
        User user = UserMapper.toDomain(entityWith(null));

        assertThat(user.getPreferredLanguage()).isNull();
    }

    @Test
    @DisplayName("a stored code maps to the matching PreferredLanguage")
    void stored_codes_map_to_enum() {
        assertThat(UserMapper.toDomain(entityWith("en")).getPreferredLanguage()).isEqualTo(PreferredLanguage.EN);
        assertThat(UserMapper.toDomain(entityWith("vi")).getPreferredLanguage()).isEqualTo(PreferredLanguage.VI);
    }

    @Test
    @DisplayName("toJpa writes the code, or null when the user never chose one")
    void to_jpa_writes_code_or_null() {
        User vi = UserMapper.toDomain(entityWith(null));
        vi.setPreferredLanguage(PreferredLanguage.VI);

        assertThat(UserMapper.toJpa(vi).getPreferredLanguage()).isEqualTo("vi");
        assertThat(UserMapper.toJpa(UserMapper.toDomain(entityWith(null))).getPreferredLanguage()).isNull();
    }

    @Test
    @DisplayName("round trip keeps null, EN and VI")
    void round_trip_keeps_value() {
        for (PreferredLanguage language : new PreferredLanguage[] {null, PreferredLanguage.EN, PreferredLanguage.VI}) {
            User user = UserMapper.toDomain(entityWith(null));
            user.setPreferredLanguage(language);

            User back = UserMapper.toDomain(UserMapper.toJpa(user));

            assertThat(back.getPreferredLanguage()).isEqualTo(language);
        }
    }

    @Test
    @DisplayName("an unknown stored code is refused by fromCode with IllegalArgumentException")
    void unknown_stored_code_is_refused() {
        assertThatThrownBy(() -> UserMapper.toDomain(entityWith("fr")))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
