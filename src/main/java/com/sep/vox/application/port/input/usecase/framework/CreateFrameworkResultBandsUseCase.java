package com.sep.vox.application.port.input.usecase.framework;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import com.sep.vox.application.exception.DataConflictException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.common.StringNormalization;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.command.framework.CreateFrameworkResultBandsCommand;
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
public class CreateFrameworkResultBandsUseCase
        implements IUseCase<CreateFrameworkResultBandsCommand, List<UUID>> {

    private final FrameworkVersionRepository frameworkVersionRepository;
    private final FrameworkResultBandRepository frameworkResultBandRepository;

    @Override
    @Transactional
    public List<UUID> execute(CreateFrameworkResultBandsCommand command) {

        FrameworkVersion version = getVersion(command);
        validateRequest(command, version);

        List<FrameworkResultBand> bandsToSave = new ArrayList<>();
        for (CreateFrameworkResultBandsCommand.ResultBandItemCommand bandCmd : command.bands()) {
            String safeCode = StringNormalization.normalizeCode(bandCmd.code());
            String safeLabel = StringNormalization.trimAndCollapseSpaces(bandCmd.label());
            bandsToSave.add(FrameworkResultBand.forVersion(
                command.versionId(),
                safeCode,
                safeLabel,
                StringNormalization.trimAndCollapseSpaces(bandCmd.description()),
                bandCmd.order()));
        }

        try {
            List<FrameworkResultBand> savedBands = frameworkResultBandRepository.saveAll(bandsToSave);
            return savedBands.stream().map(frb -> frb.getId()).collect(Collectors.toList());
        } catch (DataConflictException e) {
            throw new LocalizedIllegalArgumentException(FrameworkMessages.RESULT_CODE_OR_LABEL_ALREADY_EXISTS);
        }
    }

    private FrameworkVersion getVersion(CreateFrameworkResultBandsCommand command) {
        return frameworkVersionRepository.findById(command.versionId())
            .orElseThrow(() -> new ResourceNotFoundException(FrameworkMessages.FRAMEWORK_VERSION_NOT_FOUND));
    }

    private void validateRequest(CreateFrameworkResultBandsCommand command, FrameworkVersion version) {
        requireDraftVersionOfFramework(command, version);

        Set<String> requestCodes = new HashSet<>();
        Set<String> requestLabels = new HashSet<>();
        Set<Integer> allOrders = frameworkResultBandRepository.findByFrameworkVersionId(command.versionId())
                .stream().map(frb -> frb.getOrder()).collect(Collectors.toCollection(HashSet::new));
        for (CreateFrameworkResultBandsCommand.ResultBandItemCommand bandCmd : command.bands()) {
            requireUniqueBand(bandCmd, requestCodes, requestLabels, allOrders);
        }
        requireOrdersContinuousFromOne(allOrders);

        if (frameworkResultBandRepository.existsByFrameworkVersionIdAndCodeIn(command.versionId(), requestCodes))
            throw new LocalizedIllegalArgumentException(FrameworkMessages.RESULT_CODE_ALREADY_EXISTS);

        if (frameworkResultBandRepository.existsByFrameworkVersionIdAndLabelIn(command.versionId(), requestLabels))
            throw new LocalizedIllegalArgumentException(FrameworkMessages.RESULT_LABEL_ALREADY_EXISTS);
    }

    private void requireDraftVersionOfFramework(CreateFrameworkResultBandsCommand command, FrameworkVersion version) {
        if (!version.getFrameworkId().equals(command.frameworkId()))
            throw new LocalizedIllegalArgumentException(FrameworkMessages.VERSION_DOES_NOT_BELONG_FRAMEWORK);

        if (version.getStatus() != FrameworkVersionStatus.DRAFT)
            throw new LocalizedIllegalArgumentException(FrameworkMessages.RESULT_BANDS_CAN_ONLY_ADDED_WHILE);
    }

    private void requireUniqueBand(CreateFrameworkResultBandsCommand.ResultBandItemCommand bandCmd,
                                   Set<String> requestCodes, Set<String> requestLabels, Set<Integer> allOrders) {
        String safeCode = StringNormalization.normalizeCode(bandCmd.code());
        String safeLabel = StringNormalization.trimAndCollapseSpaces(bandCmd.label());

        if (!requestCodes.add(safeCode)) {
            throw new LocalizedIllegalArgumentException(FrameworkMessages.SUBMITTED_DATA_REPEATS_RESULT_CODE_2, safeCode);
        }
        if (!requestLabels.add(safeLabel)) {
            throw new LocalizedIllegalArgumentException(FrameworkMessages.SUBMITTED_DATA_REPEATS_RESULT_LABEL, safeLabel);
        }
        if (!allOrders.add(bandCmd.order())) {
            throw new LocalizedIllegalArgumentException(FrameworkMessages.DUPLICATE_RESULT_BAND_ORDER, String.valueOf(bandCmd.order()));
        }
    }

    private void requireOrdersContinuousFromOne(Set<Integer> allOrders) {
        for (int i = 1; i <= allOrders.size(); i++) {
            if (!allOrders.contains(i)) {
                throw new LocalizedIllegalArgumentException(FrameworkMessages.RESULT_BAND_ORDER_MUST_INCREASE_CONTINUOUSLY);
            }
        }
    }
}
