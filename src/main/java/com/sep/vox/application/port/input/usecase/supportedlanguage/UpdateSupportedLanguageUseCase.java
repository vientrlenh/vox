package com.sep.vox.application.port.input.usecase.supportedlanguage;


import com.sep.vox.application.exception.DataConflictException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.common.StringNormalization;
import com.sep.vox.application.exception.ResourceDuplicatedException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.command.supportedlanguage.UpdateSupportedLanguageCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.response.input.supportedlanguage.UpdateSupportedLanguageResponse;
import com.sep.vox.domain.repository.SupportedLanguageRepository;
import com.sep.vox.domain.valueobject.LanguageCode;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;
import com.sep.vox.domain.message.SupportedLanguageMessages;

@Service
@RequiredArgsConstructor
public class UpdateSupportedLanguageUseCase implements IUseCase<UpdateSupportedLanguageCommand, UpdateSupportedLanguageResponse> {

    private static final int MAX_CODE_LENGTH = 10;
    private static final int MAX_NAME_LENGTH = 100;
    private static final int MAX_DESCRIPTION_LENGTH = 2048;

    private final SupportedLanguageRepository supportedLanguageRepository;

    @Override
    @Transactional
    public UpdateSupportedLanguageResponse execute(UpdateSupportedLanguageCommand input) {
        UpdateSupportedLanguageCommand command = normalize(input);
        validateCommand(command);
        validateUniqueCode(command);

        try {
            int updatedRows = supportedLanguageRepository.updateMutableFields(
                command.id(),
                command.code(),
                command.codeProvided(),
                command.name(),
                command.nameProvided(),
                command.description(),
                command.descriptionProvided(),
                command.isActive(),
                command.isActiveProvided()
            );
            if (updatedRows == 0) {
                throw new ResourceNotFoundException(SupportedLanguageMessages.LANGUAGE_NOT_FOUND);
            }
            return new UpdateSupportedLanguageResponse(command.id());
        } catch (DataConflictException e) {
            throw new ResourceDuplicatedException(SupportedLanguageMessages.LANGUAGE_ALREADY_EXISTS_WITH_CODE, command.code());
        }
    }

    private UpdateSupportedLanguageCommand normalize(UpdateSupportedLanguageCommand input) {
        return new UpdateSupportedLanguageCommand(
            input.id(),
            input.codeProvided() ? StringNormalization.normalizeCode(input.code()) : null,
            input.codeProvided(),
            input.nameProvided() ? StringNormalization.trimAndCollapseSpaces(input.name()) : null,
            input.nameProvided(),
            input.descriptionProvided() && input.description() != null
                ? StringNormalization.trimAndCollapseSpaces(input.description())
                : null,
            input.descriptionProvided(),
            input.isActive(),
            input.isActiveProvided()
        );
    }

    private void validateCommand(UpdateSupportedLanguageCommand command) {
        if (!command.codeProvided() && !command.nameProvided() && !command.descriptionProvided() && !command.isActiveProvided()) {
            throw new LocalizedIllegalArgumentException(SupportedLanguageMessages.AT_LEAST_ONE_FIELD_MUST_PROVIDED_UPDATE);
        }
        if (command.codeProvided()) {
            validateCode(command.code());
        }
        if (command.nameProvided()) {
            validateName(command.name());
        }
        if (command.descriptionProvided() && command.description() != null) {
            validateDescription(command.description());
        }
        if (command.isActiveProvided() && command.isActive() == null) {
            throw new LocalizedIllegalArgumentException(SupportedLanguageMessages.INVALID_LANGUAGE_STATUS);
        }
    }

    private void validateCode(String code) {
        if (code == null || code.isBlank()) {
            throw new LocalizedIllegalArgumentException(SupportedLanguageMessages.LANGUAGE_CODE_MUST_NOT_EMPTY);
        }
        if (code.length() > MAX_CODE_LENGTH) {
            throw new LocalizedIllegalArgumentException(SupportedLanguageMessages.LANGUAGE_CODE_MUST_NOT_EXCEED_CHARACTERS);
        }
        new LanguageCode(code);
    }

    private void validateName(String name) {
        if (name == null || name.isBlank()) {
            throw new LocalizedIllegalArgumentException(SupportedLanguageMessages.LANGUAGE_NAME_MUST_NOT_EMPTY);
        }
        if (name.length() > MAX_NAME_LENGTH) {
            throw new LocalizedIllegalArgumentException(SupportedLanguageMessages.LANGUAGE_NAME_MUST_NOT_EXCEED_CHARACTERS);
        }
    }

    private void validateDescription(String description) {
        if (description.length() > MAX_DESCRIPTION_LENGTH) {
            throw new LocalizedIllegalArgumentException(SupportedLanguageMessages.LANGUAGE_DESCRIPTION_MUST_NOT_EXCEED_CHARACTERS);
        }
    }

    private void validateUniqueCode(UpdateSupportedLanguageCommand command) {
        if (!command.codeProvided()) {
            return;
        }
        supportedLanguageRepository.findByCode(command.code())
            .filter(existing -> !existing.getId().equals(command.id()))
            .ifPresent(existing -> {
                throw new ResourceDuplicatedException(SupportedLanguageMessages.LANGUAGE_ALREADY_EXISTS_WITH_CODE, command.code());
            });
    }
}
