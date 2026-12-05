package com.sep.vox.application.usecase.supportedlanguage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.query.supportedlanguage.ViewSupportedLanguageDetailsQuery;
import com.sep.vox.application.port.input.usecase.supportedlanguage.ViewSupportedLanguageDetailsUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.dto.SupportedLanguageDto;
import com.sep.vox.domain.model.supportedlanguage.SupportedLanguage;
import com.sep.vox.domain.repository.SupportedLanguageRepository;
import com.sep.vox.domain.valueobject.LanguageCode;
import com.sep.vox.domain.message.SupportedLanguageMessages;
import com.sep.vox.support.MessageTestSupport;

class ViewSupportedLanguageDetailsUseCaseTests {

    private SupportedLanguageRepository supportedLanguageRepository;
    private UserContextPort userContextPort;
    private ViewSupportedLanguageDetailsUseCase useCase;

    @BeforeEach
    void setUp() {
        supportedLanguageRepository = mock(SupportedLanguageRepository.class);
        userContextPort = mock(UserContextPort.class);
        useCase = new ViewSupportedLanguageDetailsUseCase(supportedLanguageRepository, userContextPort);
    }

    @Test
    void details_should_return_language_when_found() {
        UUID id = UUID.randomUUID();
        when(supportedLanguageRepository.findById(id)).thenReturn(Optional.of(language(id, true)));

        SupportedLanguageDto result = useCase.execute(new ViewSupportedLanguageDetailsQuery(id));

        assertThat(result.id()).isEqualTo(id);
        assertThat(result.code()).isEqualTo("EN");
    }

    @Test
    void details_should_throw_when_language_not_found() {
        UUID id = UUID.randomUUID();
        when(supportedLanguageRepository.findById(id)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = Assertions.assertThrows(
            ResourceNotFoundException.class,
            () -> useCase.execute(new ViewSupportedLanguageDetailsQuery(id))
        );

        assertThat(exception).hasMessage(SupportedLanguageMessages.LANGUAGE_NOT_FOUND.key());
        assertThat(MessageTestSupport.text(SupportedLanguageMessages.LANGUAGE_NOT_FOUND, MessageTestSupport.ENGLISH)).isEqualTo("Language not found");
        assertThat(MessageTestSupport.text(SupportedLanguageMessages.LANGUAGE_NOT_FOUND, MessageTestSupport.VIETNAMESE)).isEqualTo("Kh\u00f4ng t\u00ecm th\u1ea5y ng\u00f4n ng\u1eef");
    }

    @Test
    void details_should_throw_when_active_only_and_language_is_inactive() {
        UUID id = UUID.randomUUID();
        when(supportedLanguageRepository.findById(id)).thenReturn(Optional.of(language(id, false)));

        ResourceNotFoundException exception = org.junit.jupiter.api.Assertions.assertThrows(
            ResourceNotFoundException.class,
            () -> useCase.execute(new ViewSupportedLanguageDetailsQuery(id))
        );

        assertThat(exception).hasMessage(SupportedLanguageMessages.LANGUAGE_NOT_FOUND.key());
        assertThat(MessageTestSupport.text(SupportedLanguageMessages.LANGUAGE_NOT_FOUND, MessageTestSupport.ENGLISH)).isEqualTo("Language not found");
        assertThat(MessageTestSupport.text(SupportedLanguageMessages.LANGUAGE_NOT_FOUND, MessageTestSupport.VIETNAMESE)).isEqualTo("Kh\u00f4ng t\u00ecm th\u1ea5y ng\u00f4n ng\u1eef");
    }

    private static SupportedLanguage language(UUID id, boolean active) {
        return SupportedLanguage.builder()
            .id(id)
            .code(new LanguageCode("EN"))
            .name("English")
            .description(null)
            .active(active)
            .createdAt(Instant.now())
            .updatedAt(Instant.now())
            .createdBy(UUID.randomUUID().toString())
            .updatedBy(UUID.randomUUID().toString())
            .build();
    }
}
