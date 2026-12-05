package com.sep.vox.application.port.input.usecase.framework;

import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.exception.DataConflictException;

import com.sep.vox.application.common.StringNormalization;
import com.sep.vox.application.exception.ResourceDuplicatedException;
import com.sep.vox.application.port.input.command.framework.CreateFrameworkCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.domain.model.framework.Framework;
import com.sep.vox.domain.repository.FrameworkRepository;
import com.sep.vox.domain.valueobject.FrameworkCode;
import com.sep.vox.domain.message.FrameworkMessages;

@Service
@RequiredArgsConstructor
public class CreateFrameworkUseCase implements IUseCase<CreateFrameworkCommand, UUID> {

    private final FrameworkRepository frameworkRepository;

    @Override
    @Transactional
    public UUID execute(CreateFrameworkCommand input) {
        String code = StringNormalization.normalizeCode(input.code());
        String name = StringNormalization.trimAndCollapseSpaces(input.name());
        String description = StringNormalization.trimAndCollapseSpaces(input.description());

        Framework framework = Framework.registered(new FrameworkCode(code), name, description);

        try {
            return frameworkRepository.save(framework).getId();
        } catch (DataConflictException e) {
            throw new ResourceDuplicatedException(FrameworkMessages.FRAMEWORK_CODE_ALREADY_EXISTS);
        }
    }
}
