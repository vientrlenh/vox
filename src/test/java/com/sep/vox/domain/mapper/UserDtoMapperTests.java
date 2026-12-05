package com.sep.vox.domain.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.sep.vox.domain.dto.UserDto;
import com.sep.vox.domain.model.user.PreferredLanguage;
import com.sep.vox.domain.model.user.User;

class UserDtoMapperTests {

    private static User.Builder user() {
        return User.builder().id(UUID.randomUUID());
    }

    @Test
    @DisplayName("a user who never chose a language maps to a null preferredLanguage")
    void a_user_who_never_chose_a_language_maps_to_null() {
        UserDto dto = UserDtoMapper.toUserDto(user().build());

        assertThat(dto.preferredLanguage()).isNull();
    }

    @Test
    @DisplayName("a user with Vietnamese maps to the code vi")
    void a_user_with_vietnamese_maps_to_vi() {
        UserDto dto = UserDtoMapper.toUserDto(user().preferredLanguage(PreferredLanguage.VI).build());

        assertThat(dto.preferredLanguage()).isEqualTo("vi");
    }

    @Test
    @DisplayName("a user with English maps to the code en")
    void a_user_with_english_maps_to_en() {
        UserDto dto = UserDtoMapper.toUserDto(user().preferredLanguage(PreferredLanguage.EN).build());

        assertThat(dto.preferredLanguage()).isEqualTo("en");
    }
}
