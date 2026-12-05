package com.sep.vox.application.port.input.usecase.framework;

import java.time.Instant;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.common.StringNormalization;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.command.framework.UpdateFrameworkVersionCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.domain.model.framework.FrameworkVersion;
import com.sep.vox.domain.model.framework.FrameworkVersionStatus;
import com.sep.vox.domain.repository.FrameworkVersionRepository;
import com.sep.vox.domain.message.FrameworkMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;

@Service
@RequiredArgsConstructor
public class UpdateFrameworkVersionUseCase implements IUseCase<UpdateFrameworkVersionCommand, UUID> {

    private final FrameworkVersionRepository frameworkVersionRepository;

    @Override
    @Transactional
    public UUID execute(UpdateFrameworkVersionCommand input) {
        FrameworkVersion version = getVersion(input);

        checkValidRequest(input, version);
        frameworkVersionRepository.save(updateVersion(input, version));

        return input.versionId();
    }

    private FrameworkVersion getVersion(UpdateFrameworkVersionCommand input) {
        return frameworkVersionRepository.findByIdForUpdate(input.versionId())
            .orElseThrow(() -> new ResourceNotFoundException(FrameworkMessages.FRAMEWORK_VERSION_NOT_FOUND));
    }

    private FrameworkVersion updateVersion(UpdateFrameworkVersionCommand input, FrameworkVersion version) {
        return version.withEditableFields(
            StringNormalization.normalizeCode(input.code()),
            StringNormalization.trimAndCollapseSpaces(input.name()),
            input.descriptionProvided()
                ? StringNormalization.trimAndCollapseSpaces(input.description())
                : version.getDescription(),
            input.effectiveFrom(),
            effectiveTo(input, version));
    }

    private void checkValidRequest(UpdateFrameworkVersionCommand input, FrameworkVersion version) {
        if (!version.getFrameworkId().equals(input.frameworkId()))
            throw new LocalizedIllegalArgumentException(FrameworkMessages.VERSION_DOES_NOT_BELONG_FRAMEWORK);

        if (version.getStatus() != FrameworkVersionStatus.DRAFT)
            throw new LocalizedIllegalArgumentException(FrameworkMessages.ONLY_FRAMEWORK_VERSION_DRAFT_STATUS_CAN);

        Instant effectiveTo = effectiveTo(input, version);
        if (effectiveTo != null && !effectiveTo.isAfter(input.effectiveFrom()))
            throw new LocalizedIllegalArgumentException(FrameworkMessages.EXPIRY_DATE_MUST_AFTER_EFFECTIVE_DATE);
    }

    private Instant effectiveTo(UpdateFrameworkVersionCommand input, FrameworkVersion version) {
        return input.effectiveToProvided() ? input.effectiveTo() : version.getEffectiveTo();
    }
}
