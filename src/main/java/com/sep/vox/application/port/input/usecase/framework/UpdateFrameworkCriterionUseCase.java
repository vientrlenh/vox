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
import com.sep.vox.application.port.input.command.framework.UpdateFrameworkCriterionCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.domain.model.framework.FrameworkCriterion;
import com.sep.vox.domain.model.framework.FrameworkVersion;
import com.sep.vox.domain.model.framework.FrameworkVersionStatus;
import com.sep.vox.domain.repository.FrameworkCriterionRepository;
import com.sep.vox.domain.repository.FrameworkVersionRepository;
import com.sep.vox.domain.valueobject.framework.FrameworkCriterionCode;
import com.sep.vox.domain.message.FrameworkMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;

@Service
@RequiredArgsConstructor
public class UpdateFrameworkCriterionUseCase
        implements IUseCase<UpdateFrameworkCriterionCommand, UUID> {

    private final FrameworkVersionRepository frameworkVersionRepository;
    private final FrameworkCriterionRepository frameworkCriterionRepository;

    @Override
    @Transactional
    public UUID execute(UpdateFrameworkCriterionCommand command) {
        FrameworkVersion version = getVersion(command);
        FrameworkCriterion criterion = getCriterion(command);

        checkValidRequest(command, version, criterion);
        updateCriterion(command, criterion);

        try {
            frameworkCriterionRepository.save(criterion);
        } catch (DataConflictException e) {
            throw new LocalizedIllegalArgumentException(FrameworkMessages.CRITERION_CODE_ALREADY_EXISTS);
        }

        return criterion.getId();
    }

    private FrameworkVersion getVersion(UpdateFrameworkCriterionCommand command) {
        return frameworkVersionRepository.findById(command.versionId())
            .orElseThrow(() -> new ResourceNotFoundException(FrameworkMessages.FRAMEWORK_VERSION_NOT_FOUND));
    }

    private FrameworkCriterion getCriterion(UpdateFrameworkCriterionCommand command) {
        return frameworkCriterionRepository.findById(command.criterionId())
            .orElseThrow(() -> new ResourceNotFoundException(FrameworkMessages.CRITERION_NOT_FOUND));
    }

    private void checkValidRequest(UpdateFrameworkCriterionCommand command, FrameworkVersion version,
            FrameworkCriterion criterion) {
        if (!version.getFrameworkId().equals(command.frameworkId()))
            throw new LocalizedIllegalArgumentException(FrameworkMessages.VERSION_DOES_NOT_BELONG_FRAMEWORK);

        if (version.getStatus() != FrameworkVersionStatus.DRAFT)
            throw new LocalizedIllegalArgumentException(FrameworkMessages.CRITERIA_CAN_ONLY_UPDATED_WHILE_VERSION);

        if (!criterion.getFrameworkVersionId().equals(command.versionId()))
            throw new LocalizedIllegalArgumentException(FrameworkMessages.CRITERION_DOES_NOT_BELONG_VERSION);

        requireValidUniqueCode(command);
        requireOrderKeepsSequenceContinuous(command);
    }

    private void requireValidUniqueCode(UpdateFrameworkCriterionCommand command) {
        String safeCode = StringNormalization.normalizeCode(command.code());
        if (!FrameworkCriterionCode.ALLOWED_CODES.contains(safeCode)) {
            throw new LocalizedIllegalArgumentException(FrameworkMessages.INVALID_CRITERION_CODE, safeCode);
        }
        if (frameworkCriterionRepository.existsByFrameworkVersionIdAndCodeAndIdNot(command.versionId(), safeCode, command.criterionId())) {
            throw new LocalizedIllegalArgumentException(FrameworkMessages.CRITERION_CODE_ALREADY_EXISTS);
        }
    }

    private void requireOrderKeepsSequenceContinuous(UpdateFrameworkCriterionCommand command) {
        Set<Integer> otherOrders = frameworkCriterionRepository.findByFrameworkVersionId(command.versionId())
                .stream()
                .filter(fc -> !fc.getId().equals(command.criterionId()))
                .map(fc -> fc.getOrder())
                .collect(Collectors.toSet());
        if (!otherOrders.add(command.order())) {
            throw new LocalizedIllegalArgumentException(FrameworkMessages.DUPLICATE_CRITERION_ORDER, String.valueOf(command.order()));
        }
        int expectedOrder = otherOrders.size();
        for (int i = 1; i <= expectedOrder; i++) {
            if (!otherOrders.contains(i)) {
                throw new LocalizedIllegalArgumentException(FrameworkMessages.CRITERION_ORDER_MUST_INCREASE_CONTINUOUSLY_FROM);
            }
        }
    }

    private void updateCriterion(UpdateFrameworkCriterionCommand command, FrameworkCriterion criterion) {
        criterion.setCode(StringNormalization.normalizeCode(command.code()));
        criterion.setName(StringNormalization.trimAndCollapseSpaces(command.name()));
        if (command.descriptionProvided())
            criterion.setDescription(StringNormalization.trimAndCollapseSpaces(command.description()));
        criterion.setOrder(command.order());
    }
}
