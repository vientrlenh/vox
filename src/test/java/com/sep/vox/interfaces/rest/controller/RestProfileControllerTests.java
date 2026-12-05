package com.sep.vox.interfaces.rest.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.command.user.UpdatePreferredLanguageCommand;
import com.sep.vox.application.port.input.usecase.user.UpdatePreferredLanguageUseCase;
import com.sep.vox.application.port.input.usecase.user.ViewProfileUseCase;
import com.sep.vox.domain.dto.UserDto;
import com.sep.vox.domain.model.user.PreferredLanguage;
import com.sep.vox.support.RestControllerTest;

@RestControllerTest(RestProfileController.class)
class RestProfileControllerTests {

    private static final String PROFILE_URI = "/api/v1/profile";
    private static final String PREFERRED_LANGUAGE_URI = "/api/v1/profile/preferred-language";

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private ViewProfileUseCase viewProfileUseCase;
    @MockitoBean
    private UpdatePreferredLanguageUseCase updatePreferredLanguageUseCase;

    private static UserDto userWithLanguage(String code) {
        return new UserDto(UUID.randomUUID(), "a@vox.test", null, "Full Name", null, null, null, null,
            null, null, code);
    }

    private MvcTestResult patch(String body) {
        return mvc.patch().uri(PREFERRED_LANGUAGE_URI)
            .contentType(MediaType.APPLICATION_JSON)
            .content(body)
            .exchange();
    }

    @Test
    @WithMockUser
    @DisplayName("profile read returns the saved codes vi and en")
    void get_profile_should_return_saved_preferred_language() {
        when(viewProfileUseCase.execute(null)).thenReturn(userWithLanguage("vi"));
        assertThat(mvc.get().uri(PROFILE_URI).exchange()).hasStatusOk().bodyJson()
            .extractingPath("$.data.preferredLanguage").isEqualTo("vi");

        when(viewProfileUseCase.execute(null)).thenReturn(userWithLanguage("en"));
        assertThat(mvc.get().uri(PROFILE_URI).exchange()).hasStatusOk().bodyJson()
            .extractingPath("$.data.preferredLanguage").isEqualTo("en");
    }

    @Test
    @WithMockUser
    @DisplayName("profile read of a missing active user is refused with 404")
    void get_profile_should_return_404_when_user_not_found() {
        when(viewProfileUseCase.execute(null)).thenThrow(new ResourceNotFoundException("The requested user was not found"));

        assertThat(mvc.get().uri(PROFILE_URI).exchange()).hasStatus(404);
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "vi", "EN", "Vi"})
    @WithMockUser
    @DisplayName("update accepts either case and returns the canonical lower case code")
    void update_should_bind_codes_in_any_case(String sent) {
        PreferredLanguage expected = PreferredLanguage.fromCode(sent);
        when(updatePreferredLanguageUseCase.execute(new UpdatePreferredLanguageCommand(expected)))
            .thenReturn(userWithLanguage(expected.code()));

        MvcTestResult result = patch("{\"preferredLanguage\":\"" + sent + "\"}");

        assertThat(result).hasStatusOk().bodyJson()
            .extractingPath("$.data.preferredLanguage").isEqualTo(expected.code());
        verify(updatePreferredLanguageUseCase).execute(new UpdatePreferredLanguageCommand(expected));
    }

    @ParameterizedTest
    @ValueSource(strings = {" vi", "vi "})
    @WithMockUser
    @DisplayName("update trims surrounding whitespace: the padded code binds to the same language")
    void update_should_trim_surrounding_whitespace(String sent) {
        when(updatePreferredLanguageUseCase.execute(new UpdatePreferredLanguageCommand(PreferredLanguage.VI)))
            .thenReturn(userWithLanguage("vi"));

        MvcTestResult result = patch("{\"preferredLanguage\":\"" + sent + "\"}");

        assertThat(result).hasStatusOk().bodyJson().extractingPath("$.data.preferredLanguage").isEqualTo("vi");
        verify(updatePreferredLanguageUseCase).execute(new UpdatePreferredLanguageCommand(PreferredLanguage.VI));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"preferredLanguage\":\"\"}",
        "{\"preferredLanguage\":\"  \"}",
        "{\"preferredLanguage\":\"fr\"}",
        "{\"preferredLanguage\":null}",
        "{}"
    })
    @WithMockUser
    @DisplayName("update rejects empty, blank, unsupported, null and missing values with 400")
    void update_should_return_400_and_not_call_use_case_for_invalid_body(String body) {
        MvcTestResult result = patch(body);

        assertThat(result).hasStatus(400).bodyJson().extractingPath("$.message").isEqualTo("BAD_REQUEST");
        verifyNoInteractions(updatePreferredLanguageUseCase);
    }

    @Test
    @WithMockUser
    @DisplayName("update rejects a 1000 character value with 400 before any use case runs")
    void update_should_return_400_for_very_long_value() {
        MvcTestResult result = patch("{\"preferredLanguage\":\"" + "a".repeat(1000) + "\"}");

        assertThat(result).hasStatus(400);
        verifyNoInteractions(updatePreferredLanguageUseCase);
    }

    @Test
    @WithMockUser
    @DisplayName("update for a caller whose row is missing is refused with 404")
    void update_should_return_404_when_caller_row_is_missing() {
        when(updatePreferredLanguageUseCase.execute(any())).thenThrow(new ResourceNotFoundException("User not found"));

        assertThat(patch("{\"preferredLanguage\":\"vi\"}")).hasStatus(404);
    }

    @Test
    @DisplayName("unauthenticated read and update are refused with 401")
    void profile_endpoints_should_return_401_without_authenticated_user() {
        assertThat(mvc.get().uri(PROFILE_URI).exchange()).hasStatus(401);
        assertThat(patch("{\"preferredLanguage\":\"vi\"}")).hasStatus(401);
        verifyNoInteractions(viewProfileUseCase, updatePreferredLanguageUseCase);
    }
}
