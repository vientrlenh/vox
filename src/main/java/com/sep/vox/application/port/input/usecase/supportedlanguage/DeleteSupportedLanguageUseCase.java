package com.sep.vox.application.port.input.usecase.supportedlanguage;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.command.supportedlanguage.DeleteSupportedLanguageCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.domain.model.supportedlanguage.SupportedLanguage;
import com.sep.vox.domain.repository.SupportedLanguageRepository;
import com.sep.vox.domain.message.SupportedLanguageMessages;

@Service
@RequiredArgsConstructor
public class DeleteSupportedLanguageUseCase implements IUseCase<DeleteSupportedLanguageCommand, Void> {

    private final SupportedLanguageRepository supportedLanguageRepository;

    @Override
    @Transactional
    public Void execute(DeleteSupportedLanguageCommand input) {
        SupportedLanguage language = supportedLanguageRepository.findById(input.id())
            .orElseThrow(() -> new ResourceNotFoundException(SupportedLanguageMessages.LANGUAGE_NOT_FOUND));

        language.setActive(false);
        supportedLanguageRepository.save(language);
        return null;
    }
}
