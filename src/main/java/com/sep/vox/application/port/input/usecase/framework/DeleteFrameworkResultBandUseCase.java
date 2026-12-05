package com.sep.vox.application.port.input.usecase.framework;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.command.framework.DeleteFrameworkResultBandCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.domain.model.framework.FrameworkResultBand;
import com.sep.vox.domain.model.framework.FrameworkVersion;
import com.sep.vox.domain.model.framework.FrameworkVersionStatus;
import com.sep.vox.domain.repository.FrameworkCriterionBandRepository;
import com.sep.vox.domain.repository.FrameworkResultBandRepository;
import com.sep.vox.domain.repository.FrameworkVersionRepository;
import com.sep.vox.domain.repository.GradeLevelBandScopeRepository;
import com.sep.vox.domain.message.FrameworkMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;

@Service
@RequiredArgsConstructor
public class DeleteFrameworkResultBandUseCase
        implements IUseCase<DeleteFrameworkResultBandCommand, Void> {

    private final FrameworkVersionRepository frameworkVersionRepository;
    private final FrameworkResultBandRepository frameworkResultBandRepository;
    private final FrameworkCriterionBandRepository frameworkCriterionBandRepository;
    private final GradeLevelBandScopeRepository gradeLevelBandScopeRepository;

    @Override
    @Transactional
    public Void execute(DeleteFrameworkResultBandCommand command) {
        FrameworkVersion version = getVersion(command);
        FrameworkResultBand band = getBand(command);

        checkValidRequest(command, version, band);

        frameworkResultBandRepository.deleteById(command.bandId());
        return null;
    }

    private FrameworkVersion getVersion(DeleteFrameworkResultBandCommand command) {
        return frameworkVersionRepository.findById(command.versionId())
            .orElseThrow(() -> new ResourceNotFoundException(FrameworkMessages.FRAMEWORK_VERSION_NOT_FOUND));
    }

    private FrameworkResultBand getBand(DeleteFrameworkResultBandCommand command) {
        return frameworkResultBandRepository.findById(command.bandId())
            .orElseThrow(() -> new ResourceNotFoundException(FrameworkMessages.RESULT_BAND_NOT_FOUND));
    }

    private void checkValidRequest(DeleteFrameworkResultBandCommand command, FrameworkVersion version, FrameworkResultBand band) {
        if (!version.getFrameworkId().equals(command.frameworkId()))
            throw new LocalizedIllegalArgumentException(FrameworkMessages.VERSION_DOES_NOT_BELONG_FRAMEWORK);

        if (version.getStatus() != FrameworkVersionStatus.DRAFT)
            throw new LocalizedIllegalArgumentException(FrameworkMessages.ONLY_VERSION_DRAFT_STATUS_CAN_EDITED);

        if (!band.getFrameworkVersionId().equals(command.versionId()))
            throw new LocalizedIllegalArgumentException(FrameworkMessages.RESULT_BAND_DOES_NOT_BELONG_VERSION);

        if (frameworkCriterionBandRepository.existsByFrameworkResultBandId(command.bandId()))
            throw new LocalizedIllegalArgumentException(FrameworkMessages.CANNOT_DELETE_RESULT_BAND_CRITERION_USING);

        // V42 adds a foreign key from grade_level_band_scopes to this table. The check lives in the application layer
        // so the user gets a readable message instead of Postgres' raw constraint error.
        if (gradeLevelBandScopeRepository.existsByBandId(command.bandId()))
            throw new LocalizedIllegalArgumentException(FrameworkMessages.CANNOT_DELETE_RESULT_BAND_USED_AS);
    }
}
