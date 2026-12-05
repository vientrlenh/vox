package com.sep.vox.application.port.input.usecase.framework;

import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.command.framework.UpdateFrameworkActiveStatusCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.domain.model.framework.Framework;
import com.sep.vox.domain.model.framework.FrameworkVersionStatus;
import com.sep.vox.domain.repository.FrameworkRepository;
import com.sep.vox.domain.repository.FrameworkVersionRepository;
import com.sep.vox.domain.message.FrameworkMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;

@Service
@RequiredArgsConstructor
public class UpdateFrameworkStatusUseCase implements IUseCase<UpdateFrameworkActiveStatusCommand, UUID> {

    private final FrameworkRepository frameworkRepository;
    private final FrameworkVersionRepository frameworkVersionRepository;

    @Override
    @Transactional
    public UUID execute(UpdateFrameworkActiveStatusCommand input) {
        Framework framework = getFramework(input);
        validateRequest(input);
        updateFrameworkStatus(input, framework);
        return frameworkRepository.save(framework).getId();
    }

    private Framework getFramework(UpdateFrameworkActiveStatusCommand input) {
        return frameworkRepository.findById(input.frameworkId())
            .orElseThrow(() -> new ResourceNotFoundException(FrameworkMessages.FRAMEWORK_NOT_FOUND));
    }

    private void validateRequest(UpdateFrameworkActiveStatusCommand input) {
        if (input.isActive()
                && frameworkVersionRepository.findByFrameworkIdAndStatus(input.frameworkId(), FrameworkVersionStatus.PUBLISHED).isEmpty()) {
            throw new LocalizedIllegalArgumentException(FrameworkMessages.FRAMEWORK_MUST_HAVE_LEAST_ONE_PUBLISHED);
        }
    }

    private void updateFrameworkStatus(UpdateFrameworkActiveStatusCommand input, Framework framework) {
        framework.setActive(input.isActive());
    }
}
