package com.sep.vox.application.port.input.usecase.framework;

import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.common.StringNormalization;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.command.framework.UpdateFrameworkCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.domain.model.framework.Framework;
import com.sep.vox.domain.repository.FrameworkRepository;
import com.sep.vox.domain.message.FrameworkMessages;

@Service
@RequiredArgsConstructor
public class UpdateFrameworkUseCase implements IUseCase<UpdateFrameworkCommand, UUID> {

    private final FrameworkRepository frameworkRepository;

    @Override
    @Transactional
    public UUID execute(UpdateFrameworkCommand input) {
        Framework framework = getFramework(input);
        updateFramework(input, framework);
        return frameworkRepository.save(framework).getId();
    }

    private Framework getFramework(UpdateFrameworkCommand input) {
        return frameworkRepository.findById(input.frameworkId())
            .orElseThrow(() -> new ResourceNotFoundException(FrameworkMessages.FRAMEWORK_NOT_FOUND));
    }

    private void updateFramework(UpdateFrameworkCommand input, Framework framework) {
        framework.setName(StringNormalization.trimAndCollapseSpaces(input.name()));
        framework.setDescription(StringNormalization.trimAndCollapseSpaces(input.description()));
    }
}
