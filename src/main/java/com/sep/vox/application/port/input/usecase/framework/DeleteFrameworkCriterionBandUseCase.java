package com.sep.vox.application.port.input.usecase.framework;


import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.command.framework.DeleteFrameworkCriterionBandCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.domain.model.framework.FrameworkCriterion;
import com.sep.vox.domain.model.framework.FrameworkCriterionBand;
import com.sep.vox.domain.model.framework.FrameworkVersion;
import com.sep.vox.domain.model.framework.FrameworkVersionStatus;
import com.sep.vox.domain.repository.FrameworkCriterionBandRepository;
import com.sep.vox.domain.repository.FrameworkCriterionRepository;
import com.sep.vox.domain.repository.FrameworkVersionRepository;
import com.sep.vox.domain.message.FrameworkMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;

@Service
@RequiredArgsConstructor
public class DeleteFrameworkCriterionBandUseCase
        implements IUseCase<DeleteFrameworkCriterionBandCommand, Void> {

    private final FrameworkVersionRepository frameworkVersionRepository;
    private final FrameworkCriterionRepository frameworkCriterionRepository;
    private final FrameworkCriterionBandRepository frameworkCriterionBandRepository;

    @Override
    @Transactional
    public Void execute(DeleteFrameworkCriterionBandCommand command) {
        FrameworkVersion version = getVersion(command);
        FrameworkCriterion criterion = getCriterion(command);
        FrameworkCriterionBand band = getBand(command);

        checkValidRequest(command, version, criterion, band);
        frameworkCriterionBandRepository.deleteById(command.bandId());
        return null;
    }

    private FrameworkVersion getVersion(DeleteFrameworkCriterionBandCommand command) {
        return frameworkVersionRepository.findById(command.versionId())
            .orElseThrow(() -> new ResourceNotFoundException(FrameworkMessages.FRAMEWORK_VERSION_NOT_FOUND));
    }

    private FrameworkCriterion getCriterion(DeleteFrameworkCriterionBandCommand command) {
        return frameworkCriterionRepository.findById(command.criterionId())
            .orElseThrow(() -> new ResourceNotFoundException(FrameworkMessages.CRITERION_NOT_FOUND));
    }

    private FrameworkCriterionBand getBand(DeleteFrameworkCriterionBandCommand command) {
        return frameworkCriterionBandRepository.findById(command.bandId())
            .orElseThrow(() -> new ResourceNotFoundException(FrameworkMessages.BAND_NOT_FOUND));
    }

    private void checkValidRequest(DeleteFrameworkCriterionBandCommand command, FrameworkVersion version,
            FrameworkCriterion criterion, FrameworkCriterionBand band) {
        if (!version.getFrameworkId().equals(command.frameworkId()))
            throw new LocalizedIllegalArgumentException(FrameworkMessages.VERSION_DOES_NOT_BELONG_FRAMEWORK);

        if (version.getStatus() != FrameworkVersionStatus.DRAFT)
            throw new LocalizedIllegalArgumentException(FrameworkMessages.ONLY_VERSION_DRAFT_STATUS_CAN_EDITED);

        if (!criterion.getFrameworkVersionId().equals(command.versionId()))
            throw new LocalizedIllegalArgumentException(FrameworkMessages.CRITERION_DOES_NOT_BELONG_VERSION);

        if (!band.getFrameworkCriterionId().equals(command.criterionId()))
            throw new LocalizedIllegalArgumentException(FrameworkMessages.BAND_DOES_NOT_BELONG_CRITERION);
    }
}
