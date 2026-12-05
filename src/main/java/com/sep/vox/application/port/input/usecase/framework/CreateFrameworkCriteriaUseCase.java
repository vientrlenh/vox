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
import com.sep.vox.application.port.input.command.framework.CreateFrameworkCriteriaCommand;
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
public class CreateFrameworkCriteriaUseCase
        implements IUseCase<CreateFrameworkCriteriaCommand, List<UUID>> {

    private final FrameworkVersionRepository frameworkVersionRepository;
    private final FrameworkCriterionRepository frameworkCriterionRepository;

    @Override
    @Transactional
    public List<UUID> execute(CreateFrameworkCriteriaCommand command) {

        FrameworkVersion version = getVersion(command);
        validateRequest(command, version);

        List<FrameworkCriterion> criteriaToSave = new ArrayList<>(command.criteria().size());
        for (CreateFrameworkCriteriaCommand.CriterionItemCommand criterionCmd : command.criteria()) {
            criteriaToSave.add(FrameworkCriterion.forVersion(
                command.versionId(),
                StringNormalization.normalizeCode(criterionCmd.code()),
                StringNormalization.trimAndCollapseSpaces(criterionCmd.name()),
                StringNormalization.trimAndCollapseSpaces(criterionCmd.description()),
                criterionCmd.order()));
        }

        try {
            return frameworkCriterionRepository.saveAll(criteriaToSave)
                    .stream()
                    .map(fc -> fc.getId())
                    .collect(Collectors.toList());
        } catch (DataConflictException e) {
            throw new LocalizedIllegalArgumentException(FrameworkMessages.CRITERION_CODE_ALREADY_EXISTS_DATABASE);
        }
    }

    private FrameworkVersion getVersion(CreateFrameworkCriteriaCommand command) {
        return frameworkVersionRepository.findById(command.versionId())
            .orElseThrow(() -> new ResourceNotFoundException(FrameworkMessages.FRAMEWORK_VERSION_NOT_FOUND));
    }

    private void validateRequest(CreateFrameworkCriteriaCommand command, FrameworkVersion version) {
        requireDraftVersionOfFramework(command, version);

        Set<String> requestCodes = new HashSet<>();
        Set<Integer> allOrders = frameworkCriterionRepository.findByFrameworkVersionId(command.versionId())
                .stream().map(fc ->fc.getOrder()).collect(Collectors.toCollection(HashSet::new));
        for (CreateFrameworkCriteriaCommand.CriterionItemCommand criterionCmd : command.criteria()) {
            requireUniqueValidCriterion(criterionCmd, requestCodes, allOrders);
        }
        requireOrdersContinuousFromOne(allOrders);

        if (frameworkCriterionRepository.existsByFrameworkVersionIdAndCodeIn(command.versionId(), requestCodes))
            throw new LocalizedIllegalArgumentException(FrameworkMessages.CRITERION_CODE_ALREADY_EXISTS);
    }

    private void requireDraftVersionOfFramework(CreateFrameworkCriteriaCommand command, FrameworkVersion version) {
        if (!version.getFrameworkId().equals(command.frameworkId()))
            throw new LocalizedIllegalArgumentException(FrameworkMessages.VERSION_DOES_NOT_BELONG_FRAMEWORK);

        if (version.getStatus() != FrameworkVersionStatus.DRAFT)
            throw new LocalizedIllegalArgumentException(FrameworkMessages.CRITERIA_CAN_ONLY_ADDED_WHILE_VERSION);
    }

    private void requireUniqueValidCriterion(CreateFrameworkCriteriaCommand.CriterionItemCommand criterionCmd,
                                             Set<String> requestCodes, Set<Integer> allOrders) {
        String safeCode = StringNormalization.normalizeCode(criterionCmd.code());
        if (!FrameworkCriterionCode.ALLOWED_CODES.contains(safeCode)) {
            throw new LocalizedIllegalArgumentException(FrameworkMessages.INVALID_CRITERION_CODE, safeCode);
        }
        if (!requestCodes.add(safeCode)) {
            throw new LocalizedIllegalArgumentException(FrameworkMessages.SUBMITTED_DATA_REPEATS_CRITERION_CODE, safeCode);
        }
        if (!allOrders.add(criterionCmd.order())) {
            throw new LocalizedIllegalArgumentException(FrameworkMessages.DUPLICATE_CRITERION_ORDER, String.valueOf(criterionCmd.order()));
        }
    }

    private void requireOrdersContinuousFromOne(Set<Integer> allOrders) {
        for (int i = 1; i <= allOrders.size(); i++) {
            if (!allOrders.contains(i)) {
                throw new LocalizedIllegalArgumentException(FrameworkMessages.CRITERION_ORDER_MUST_INCREASE_CONTINUOUSLY_FROM);
            }
        }
    }
}
