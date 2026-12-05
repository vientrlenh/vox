package com.sep.vox.application.port.input.usecase.framework;

import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import com.sep.vox.application.exception.DataConflictException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.common.StringNormalization;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.command.framework.UpdateFrameworkResultBandCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.domain.model.framework.FrameworkResultBand;
import com.sep.vox.domain.model.framework.FrameworkVersion;
import com.sep.vox.domain.model.framework.FrameworkVersionStatus;
import com.sep.vox.domain.repository.FrameworkResultBandRepository;
import com.sep.vox.domain.repository.FrameworkVersionRepository;
import com.sep.vox.domain.message.FrameworkMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;

@Service
@RequiredArgsConstructor
public class UpdateFrameworkResultBandUseCase
        implements IUseCase<UpdateFrameworkResultBandCommand, UUID> {

    private final FrameworkVersionRepository frameworkVersionRepository;
    private final FrameworkResultBandRepository frameworkResultBandRepository;

    @Override
    @Transactional
    public UUID execute(UpdateFrameworkResultBandCommand command) {
        FrameworkVersion version = getVersion(command);
        FrameworkResultBand band = getBand(command);

        checkValidRequest(command, version, band);
        updateResultBand(command, band);

        try {
            frameworkResultBandRepository.save(band);
        } catch (DataConflictException e) {
            throw new LocalizedIllegalArgumentException(FrameworkMessages.RESULT_CODE_OR_LABEL_ALREADY_EXISTS);
        }

        return band.getId();
    }

    private FrameworkVersion getVersion(UpdateFrameworkResultBandCommand command) {
        return frameworkVersionRepository.findById(command.versionId())
            .orElseThrow(() -> new ResourceNotFoundException(FrameworkMessages.FRAMEWORK_VERSION_NOT_FOUND));
    }

    private FrameworkResultBand getBand(UpdateFrameworkResultBandCommand command) {
        return frameworkResultBandRepository.findById(command.bandId())
            .orElseThrow(() -> new ResourceNotFoundException(FrameworkMessages.RESULT_BAND_NOT_FOUND));
    }

    private void checkValidRequest(UpdateFrameworkResultBandCommand command, FrameworkVersion version, FrameworkResultBand band) {
        if (!version.getFrameworkId().equals(command.frameworkId()))
            throw new LocalizedIllegalArgumentException(FrameworkMessages.VERSION_DOES_NOT_BELONG_FRAMEWORK);

        if (version.getStatus() != FrameworkVersionStatus.DRAFT)
            throw new LocalizedIllegalArgumentException(FrameworkMessages.RESULT_BANDS_CAN_ONLY_UPDATED_WHILE);

        if (!band.getFrameworkVersionId().equals(command.versionId()))
            throw new LocalizedIllegalArgumentException(FrameworkMessages.RESULT_BAND_DOES_NOT_BELONG_VERSION);

        requireUniqueCodeAndLabel(command);
        requireOrderKeepsSequenceContinuous(command);
    }

    private void requireUniqueCodeAndLabel(UpdateFrameworkResultBandCommand command) {
        String safeCode = StringNormalization.normalizeCode(command.code());
        String safeLabel = StringNormalization.trimAndCollapseSpaces(command.label());
        if (frameworkResultBandRepository.existsByFrameworkVersionIdAndCodeAndIdNot(command.versionId(), safeCode, command.bandId())) {
            throw new LocalizedIllegalArgumentException(FrameworkMessages.RESULT_CODE_ALREADY_EXISTS);
        }
        if (frameworkResultBandRepository.existsByFrameworkVersionIdAndLabelAndIdNot(command.versionId(), safeLabel, command.bandId())) {
            throw new LocalizedIllegalArgumentException(FrameworkMessages.RESULT_LABEL_ALREADY_EXISTS);
        }
    }

    private void requireOrderKeepsSequenceContinuous(UpdateFrameworkResultBandCommand command) {
        Set<Integer> otherOrders = frameworkResultBandRepository.findByFrameworkVersionId(command.versionId())
                .stream()
                .filter(frb -> !frb.getId().equals(command.bandId()))
                .map(frb -> frb.getOrder())
                .collect(Collectors.toSet());
        if (!otherOrders.add(command.order())) {
            throw new LocalizedIllegalArgumentException(FrameworkMessages.DUPLICATE_RESULT_BAND_ORDER, String.valueOf(command.order()));
        }
        int expectedOrder = otherOrders.size();
        for (int i = 1; i <= expectedOrder; i++) {
            if (!otherOrders.contains(i)) {
                throw new LocalizedIllegalArgumentException(FrameworkMessages.RESULT_BAND_ORDER_MUST_INCREASE_CONTINUOUSLY);
            }
        }
    }

    private void updateResultBand(UpdateFrameworkResultBandCommand command, FrameworkResultBand band) {
        band.setCode(StringNormalization.normalizeCode(command.code()));
        band.setLabel(StringNormalization.trimAndCollapseSpaces(command.label()));
        if (command.descriptionProvided())
            band.setDescription(StringNormalization.trimAndCollapseSpaces(command.description()));
        band.setOrder(command.order());
    }
}
