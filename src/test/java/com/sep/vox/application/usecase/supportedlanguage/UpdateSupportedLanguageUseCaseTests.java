package com.sep.vox.application.usecase.supportedlanguage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import com.sep.vox.application.exception.DataConflictException;

import com.sep.vox.application.exception.ResourceDuplicatedException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.command.supportedlanguage.UpdateSupportedLanguageCommand;
import com.sep.vox.application.port.input.usecase.supportedlanguage.UpdateSupportedLanguageUseCase;
import com.sep.vox.application.response.input.supportedlanguage.UpdateSupportedLanguageResponse;
import com.sep.vox.domain.model.supportedlanguage.SupportedLanguage;
import com.sep.vox.domain.repository.SupportedLanguageRepository;
import com.sep.vox.domain.valueobject.LanguageCode;
import com.sep.vox.domain.message.SupportedLanguageMessages;
import com.sep.vox.support.MessageTestSupport;

class UpdateSupportedLanguageUseCaseTests {

    private SupportedLanguageRepository supportedLanguageRepository;
    private UpdateSupportedLanguageUseCase useCase;

    @BeforeEach
    void setUp() {
        supportedLanguageRepository = mock(SupportedLanguageRepository.class);
        useCase = new UpdateSupportedLanguageUseCase(supportedLanguageRepository);
    }

    @Test
    void update_should_call_single_update_statement_with_normalized_values_and_audit_fields() {
        UUID id = UUID.randomUUID();
        UpdateSupportedLanguageCommand command = new UpdateSupportedLanguageCommand(
            id,
            " fr ",
            true,
            "  French   Language  ",
            true,
            "  New   description  ",
            true,
            false,
            true
        );
        when(supportedLanguageRepository.findByCode("FR")).thenReturn(Optional.empty());
        when(supportedLanguageRepository.updateMutableFields(
            eq(id),
            eq("FR"),
            eq(true),
            eq("French Language"),
            eq(true),
            eq("New description"),
            eq(true),
            eq(false),
            eq(true)
        )).thenReturn(1);

        UpdateSupportedLanguageResponse result = useCase.execute(command);

        assertThat(result.supportedLanguageId()).isEqualTo(id);
        verify(supportedLanguageRepository).updateMutableFields(
            eq(id),
            eq("FR"),
            eq(true),
            eq("French Language"),
            eq(true),
            eq("New description"),
            eq(true),
            eq(false),
            eq(true)
        );
    }

    @Test
    void update_should_clear_description_when_description_is_provided_as_null() {
        UUID id = UUID.randomUUID();
        UpdateSupportedLanguageCommand command = new UpdateSupportedLanguageCommand(id, null, false, null, false, null, true, null, false);
        when(supportedLanguageRepository.updateMutableFields(
            eq(id),
            isNull(),
            eq(false),
            isNull(),
            eq(false),
            isNull(),
            eq(true),
            isNull(),
            eq(false)
        )).thenReturn(1);

        useCase.execute(command);

        verify(supportedLanguageRepository).updateMutableFields(
            eq(id),
            isNull(),
            eq(false),
            isNull(),
            eq(false),
            isNull(),
            eq(true),
            isNull(),
            eq(false)
        );
    }

    @Test
    void update_should_throw_when_code_belongs_to_another_language() {
        UUID id = UUID.randomUUID();
        UUID otherId = UUID.randomUUID();
        UpdateSupportedLanguageCommand command = new UpdateSupportedLanguageCommand(id, "fr", true, null, false, null, false, null, false);
        when(supportedLanguageRepository.findByCode("FR")).thenReturn(Optional.of(language(otherId, "FR", "French", null, true)));

        ResourceDuplicatedException exception = assertThrows(ResourceDuplicatedException.class, () -> useCase.execute(command));

        assertThat(exception).hasMessage(SupportedLanguageMessages.LANGUAGE_ALREADY_EXISTS_WITH_CODE.key());
        assertThat(MessageTestSupport.text(SupportedLanguageMessages.LANGUAGE_ALREADY_EXISTS_WITH_CODE, MessageTestSupport.ENGLISH, "FR")).isEqualTo("Language already exists with code: FR");
        assertThat(MessageTestSupport.text(SupportedLanguageMessages.LANGUAGE_ALREADY_EXISTS_WITH_CODE, MessageTestSupport.VIETNAMESE, "FR")).isEqualTo("\u0110\u00e3 t\u1ed3n t\u1ea1i ng\u00f4n ng\u1eef v\u1edbi m\u00e3: FR");
        verify(supportedLanguageRepository, never()).updateMutableFields(any(), any(), any(Boolean.class), any(), any(Boolean.class),
            any(), any(Boolean.class), any(), any(Boolean.class));
    }

    @Test
    void update_should_allow_same_code_on_same_language() {
        UUID id = UUID.randomUUID();
        SupportedLanguage existing = language(id, "EN", "English", null, true);
        UpdateSupportedLanguageCommand command = new UpdateSupportedLanguageCommand(id, "en", true, null, false, null, false, null, false);
        when(supportedLanguageRepository.findByCode("EN")).thenReturn(Optional.of(existing));
        when(supportedLanguageRepository.updateMutableFields(
            eq(id),
            eq("EN"),
            eq(true),
            isNull(),
            eq(false),
            isNull(),
            eq(false),
            isNull(),
            eq(false)
        )).thenReturn(1);

        UpdateSupportedLanguageResponse result = useCase.execute(command);

        assertThat(result.supportedLanguageId()).isEqualTo(id);
    }

    @Test
    void update_should_throw_when_no_field_is_provided() {
        UUID id = UUID.randomUUID();
        UpdateSupportedLanguageCommand command = new UpdateSupportedLanguageCommand(id, null, false, null, false, null, false, null, false);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () -> useCase.execute(command));

        assertThat(exception).hasMessage(SupportedLanguageMessages.AT_LEAST_ONE_FIELD_MUST_PROVIDED_UPDATE.key());
        assertThat(MessageTestSupport.text(SupportedLanguageMessages.AT_LEAST_ONE_FIELD_MUST_PROVIDED_UPDATE, MessageTestSupport.ENGLISH)).isEqualTo("At least one field must be provided to update");
        assertThat(MessageTestSupport.text(SupportedLanguageMessages.AT_LEAST_ONE_FIELD_MUST_PROVIDED_UPDATE, MessageTestSupport.VIETNAMESE)).isEqualTo("C\u1ea7n cung c\u1ea5p \u00edt nh\u1ea5t m\u1ed9t tr\u01b0\u1eddng \u0111\u1ec3 c\u1eadp nh\u1eadt");
        verify(supportedLanguageRepository, never()).updateMutableFields(any(), any(), any(Boolean.class), any(), any(Boolean.class),
            any(), any(Boolean.class), any(), any(Boolean.class));
    }

    @Test
    void update_should_throw_when_name_is_blank() {
        UUID id = UUID.randomUUID();
        UpdateSupportedLanguageCommand command = new UpdateSupportedLanguageCommand(id, null, false, "   ", true, null, false, null, false);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () -> useCase.execute(command));

        assertThat(exception).hasMessage(SupportedLanguageMessages.LANGUAGE_NAME_MUST_NOT_EMPTY.key());
        assertThat(MessageTestSupport.text(SupportedLanguageMessages.LANGUAGE_NAME_MUST_NOT_EMPTY, MessageTestSupport.ENGLISH)).isEqualTo("Language name must not be empty");
        assertThat(MessageTestSupport.text(SupportedLanguageMessages.LANGUAGE_NAME_MUST_NOT_EMPTY, MessageTestSupport.VIETNAMESE)).isEqualTo("T\u00ean ng\u00f4n ng\u1eef kh\u00f4ng \u0111\u01b0\u1ee3c \u0111\u1ec3 tr\u1ed1ng");
        verify(supportedLanguageRepository, never()).updateMutableFields(any(), any(), any(Boolean.class), any(), any(Boolean.class),
            any(), any(Boolean.class), any(), any(Boolean.class));
    }

    @Test
    void update_should_throw_when_code_is_invalid() {
        UUID id = UUID.randomUUID();
        UpdateSupportedLanguageCommand command = new UpdateSupportedLanguageCommand(id, "en-us", true, null, false, null, false, null, false);

        assertThrows(IllegalArgumentException.class, () -> useCase.execute(command));

        verify(supportedLanguageRepository, never()).updateMutableFields(any(), any(), any(Boolean.class), any(), any(Boolean.class),
            any(), any(Boolean.class), any(), any(Boolean.class));
    }

    @Test
    void update_should_throw_when_description_is_too_long() {
        UUID id = UUID.randomUUID();
        UpdateSupportedLanguageCommand command = new UpdateSupportedLanguageCommand(id, null, false, null, false, "a".repeat(2049), true, null, false);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () -> useCase.execute(command));

        assertThat(exception).hasMessage(SupportedLanguageMessages.LANGUAGE_DESCRIPTION_MUST_NOT_EXCEED_CHARACTERS.key());
        assertThat(MessageTestSupport.text(SupportedLanguageMessages.LANGUAGE_DESCRIPTION_MUST_NOT_EXCEED_CHARACTERS, MessageTestSupport.ENGLISH)).isEqualTo("Language description must not exceed 2048 characters");
        assertThat(MessageTestSupport.text(SupportedLanguageMessages.LANGUAGE_DESCRIPTION_MUST_NOT_EXCEED_CHARACTERS, MessageTestSupport.VIETNAMESE)).isEqualTo("M\u00f4 t\u1ea3 ng\u00f4n ng\u1eef kh\u00f4ng \u0111\u01b0\u1ee3c v\u01b0\u1ee3t qu\u00e1 2048 k\u00fd t\u1ef1");
        verify(supportedLanguageRepository, never()).updateMutableFields(any(), any(), any(Boolean.class), any(), any(Boolean.class),
            any(), any(Boolean.class), any(), any(Boolean.class));
    }

    @Test
    void update_should_throw_when_update_statement_returns_zero() {
        UUID id = UUID.randomUUID();
        UpdateSupportedLanguageCommand command = new UpdateSupportedLanguageCommand(id, "FR", true, null, false, null, false, null, false);
        when(supportedLanguageRepository.findByCode("FR")).thenReturn(Optional.empty());
        when(supportedLanguageRepository.updateMutableFields(
            eq(id),
            eq("FR"),
            eq(true),
            isNull(),
            eq(false),
            isNull(),
            eq(false),
            isNull(),
            eq(false)
        )).thenReturn(0);

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> useCase.execute(command));

        assertThat(exception).hasMessage(SupportedLanguageMessages.LANGUAGE_NOT_FOUND.key());
        assertThat(MessageTestSupport.text(SupportedLanguageMessages.LANGUAGE_NOT_FOUND, MessageTestSupport.ENGLISH)).isEqualTo("Language not found");
        assertThat(MessageTestSupport.text(SupportedLanguageMessages.LANGUAGE_NOT_FOUND, MessageTestSupport.VIETNAMESE)).isEqualTo("Kh\u00f4ng t\u00ecm th\u1ea5y ng\u00f4n ng\u1eef");
    }

    @Test
    void update_should_rethrow_database_duplicate_as_duplicated_exception() {
        UUID id = UUID.randomUUID();
        UpdateSupportedLanguageCommand command = new UpdateSupportedLanguageCommand(id, "FR", true, null, false, null, false, null, false);
        when(supportedLanguageRepository.findByCode("FR")).thenReturn(Optional.empty());
        when(supportedLanguageRepository.updateMutableFields(
            eq(id),
            eq("FR"),
            eq(true),
            isNull(),
            eq(false),
            isNull(),
            eq(false),
            isNull(),
            eq(false)
        )).thenThrow(new DataConflictException("duplicate", null));

        ResourceDuplicatedException exception = assertThrows(ResourceDuplicatedException.class, () -> useCase.execute(command));

        assertThat(exception).hasMessage(SupportedLanguageMessages.LANGUAGE_ALREADY_EXISTS_WITH_CODE.key());
        assertThat(MessageTestSupport.text(SupportedLanguageMessages.LANGUAGE_ALREADY_EXISTS_WITH_CODE, MessageTestSupport.ENGLISH, "FR")).isEqualTo("Language already exists with code: FR");
        assertThat(MessageTestSupport.text(SupportedLanguageMessages.LANGUAGE_ALREADY_EXISTS_WITH_CODE, MessageTestSupport.VIETNAMESE, "FR")).isEqualTo("\u0110\u00e3 t\u1ed3n t\u1ea1i ng\u00f4n ng\u1eef v\u1edbi m\u00e3: FR");
    }

    private static SupportedLanguage language(UUID id, String code, String name, String description, boolean active) {
        return SupportedLanguage.builder()
            .id(id)
            .code(new LanguageCode(code))
            .name(name)
            .description(description)
            .active(active)
            .createdAt(Instant.now())
            .updatedAt(Instant.now())
            .createdBy(UUID.randomUUID().toString())
            .updatedBy(UUID.randomUUID().toString())
            .build();
    }
}
