package com.sep.vox.application.port.input.usecase.framework;

import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.common.StringNormalization;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.command.framework.UpdateFrameworkCriterionBandCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.domain.model.framework.FrameworkCriterion;
import com.sep.vox.domain.model.framework.FrameworkCriterionBand;
import com.sep.vox.domain.model.framework.FrameworkVersion;
import com.sep.vox.domain.model.framework.FrameworkVersionStatus;
import com.sep.vox.domain.repository.FrameworkCriterionBandRepository;
import com.sep.vox.domain.repository.FrameworkCriterionRepository;
import com.sep.vox.domain.repository.FrameworkVersionRepository;
import com.sep.vox.domain.valueobject.framework.FrameworkCriterionSignals;
import com.sep.vox.domain.message.FrameworkMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;

@Service
@RequiredArgsConstructor
public class UpdateFrameworkCriterionBandUseCase
        implements IUseCase<UpdateFrameworkCriterionBandCommand, UUID> {

    private final FrameworkVersionRepository frameworkVersionRepository;
    private final FrameworkCriterionRepository frameworkCriterionRepository;
    private final FrameworkCriterionBandRepository frameworkCriterionBandRepository;

    @Override
    @Transactional
    public UUID execute(UpdateFrameworkCriterionBandCommand command) {
        FrameworkVersion version = getVersion(command);
        FrameworkCriterion criterion = getCriterion(command);
        FrameworkCriterionBand band = getBand(command);

        checkValidRequest(command, version, criterion, band);
        updateCriterionBand(command, band);

        frameworkCriterionBandRepository.save(band);
        return band.getId();
    }

    private FrameworkVersion getVersion(UpdateFrameworkCriterionBandCommand command) {
        return frameworkVersionRepository.findById(command.versionId())
            .orElseThrow(() -> new ResourceNotFoundException(FrameworkMessages.FRAMEWORK_VERSION_NOT_FOUND));
    }

    private FrameworkCriterion getCriterion(UpdateFrameworkCriterionBandCommand command) {
        return frameworkCriterionRepository.findById(command.criterionId())
            .orElseThrow(() -> new ResourceNotFoundException(FrameworkMessages.CRITERION_NOT_FOUND));
    }

    private FrameworkCriterionBand getBand(UpdateFrameworkCriterionBandCommand command) {
        return frameworkCriterionBandRepository.findById(command.bandId())
            .orElseThrow(() -> new ResourceNotFoundException(FrameworkMessages.BAND_NOT_FOUND));
    }

    private void checkValidRequest(UpdateFrameworkCriterionBandCommand command, FrameworkVersion version,
            FrameworkCriterion criterion, FrameworkCriterionBand band) {
        if (!version.getFrameworkId().equals(command.frameworkId()))
            throw new LocalizedIllegalArgumentException(FrameworkMessages.VERSION_DOES_NOT_BELONG_FRAMEWORK);

        if (version.getStatus() != FrameworkVersionStatus.DRAFT)
            throw new LocalizedIllegalArgumentException(FrameworkMessages.BANDS_CAN_ONLY_UPDATED_WHILE_VERSION);

        if (!criterion.getFrameworkVersionId().equals(command.versionId()))
            throw new LocalizedIllegalArgumentException(FrameworkMessages.CRITERION_DOES_NOT_BELONG_VERSION);

        if (!band.getFrameworkCriterionId().equals(command.criterionId()))
            throw new LocalizedIllegalArgumentException(FrameworkMessages.BAND_DOES_NOT_BELONG_CRITERION);
    }

    private void updateCriterionBand(UpdateFrameworkCriterionBandCommand command, FrameworkCriterionBand band) {
        if (shouldChangeDescriptor(command))
            band.setDescriptor(StringNormalization.trimAndCollapseSpaces(command.descriptor()));

        if (hasSignals(command.positiveSignals())) 
            band.setPositiveSignals(command.positiveSignals());

        if (hasSignals(command.negativeSignals())) 
            band.setNegativeSignals(command.negativeSignals());

    }

    private boolean shouldChangeDescriptor(UpdateFrameworkCriterionBandCommand command) {
        return command.descriptorProvided() && (command.descriptor() == null || !command.descriptor().isEmpty());
    }

    private boolean hasSignals(FrameworkCriterionSignals signals) {
        return signals != null && !signals.values().isEmpty();
    }
}
