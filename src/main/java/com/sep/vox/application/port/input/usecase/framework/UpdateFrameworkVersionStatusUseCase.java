package com.sep.vox.application.port.input.usecase.framework;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.command.framework.UpdateFrameworkVersionStatusCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.domain.model.framework.FrameworkCriterion;
import com.sep.vox.domain.model.framework.FrameworkCriterionBand;
import com.sep.vox.domain.model.framework.FrameworkVersion;
import com.sep.vox.domain.model.framework.FrameworkVersionStatus;
import com.sep.vox.domain.repository.FrameworkCriterionBandRepository;
import com.sep.vox.domain.repository.FrameworkCriterionRepository;
import com.sep.vox.domain.repository.FrameworkRepository;
import com.sep.vox.domain.repository.FrameworkResultBandRepository;
import com.sep.vox.domain.repository.FrameworkVersionRepository;
import com.sep.vox.domain.valueobject.framework.FrameworkCriterionCode;
import com.sep.vox.domain.message.FrameworkMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;

@Service
@RequiredArgsConstructor
public class UpdateFrameworkVersionStatusUseCase implements IUseCase<UpdateFrameworkVersionStatusCommand, UUID> {

    private final FrameworkRepository frameworkRepository;
    private final FrameworkVersionRepository frameworkVersionRepository;
    private final FrameworkCriterionRepository frameworkCriterionRepository;
    private final FrameworkResultBandRepository frameworkResultBandRepository;
    private final FrameworkCriterionBandRepository frameworkCriterionBandRepository;

    @Override
    @Transactional
    public UUID execute(UpdateFrameworkVersionStatusCommand input) {
        getFramework(input);
        FrameworkVersion version = getVersion(input);

        checkValidRequest(input, version);
        int updated = frameworkVersionRepository.updateStatus(input.versionId(), input.status());
        if (updated == 0) {
            throw new ResourceNotFoundException(FrameworkMessages.FRAMEWORK_VERSION_UPDATE_STATUS_NOT_FOUND);
        }
        return input.versionId();
    }

    private void getFramework(UpdateFrameworkVersionStatusCommand input) {
        frameworkRepository.findFrameworkByIdForUpdate(input.frameworkId())
            .orElseThrow(() -> new ResourceNotFoundException(FrameworkMessages.FRAMEWORK_NOT_FOUND));
    }

    private FrameworkVersion getVersion(UpdateFrameworkVersionStatusCommand input) {
        return frameworkVersionRepository.findByIdForUpdate(input.versionId())
            .orElseThrow(() -> new ResourceNotFoundException(FrameworkMessages.FRAMEWORK_VERSION_NOT_FOUND));
    }

    private void checkValidRequest(UpdateFrameworkVersionStatusCommand input, FrameworkVersion version) {
        if (!version.getFrameworkId().equals(input.frameworkId()))
            throw new LocalizedIllegalArgumentException(FrameworkMessages.VERSION_DOES_NOT_BELONG_FRAMEWORK);

        if (input.status() == FrameworkVersionStatus.PUBLISHED) {
            validatePublishable(input, version);
        } else if (input.status() == FrameworkVersionStatus.ARCHIVED) {
            if (version.getStatus() != FrameworkVersionStatus.PUBLISHED)
                throw new LocalizedIllegalArgumentException(FrameworkMessages.ONLY_VERSION_PUBLISHED_STATUS_CAN_ARCHIVED);
        } else {
            throw new LocalizedIllegalArgumentException(FrameworkMessages.INVALID_STATUS_UPDATE);
        }
    }

    private void validatePublishable(UpdateFrameworkVersionStatusCommand input, FrameworkVersion version) {
        if (version.getStatus() != FrameworkVersionStatus.DRAFT)
            throw new LocalizedIllegalArgumentException(FrameworkMessages.ONLY_VERSION_DRAFT_STATUS_CAN_PUBLISHED);
        if (!frameworkCriterionRepository.existsByFrameworkVersionId(input.versionId()))
            throw new LocalizedIllegalArgumentException(FrameworkMessages.FRAMEWORK_VERSION_MUST_HAVE_LEAST_ONE);
        if (!frameworkResultBandRepository.existsByFrameworkVersionId(input.versionId()))
            throw new LocalizedIllegalArgumentException(FrameworkMessages.FRAMEWORK_VERSION_MUST_HAVE_LEAST_ONE_2);
        validateEveryCriterionHasBandsWithSignals(input.versionId());
        validateNoConflictingPublished(input.frameworkId(), input.versionId(), version.getEffectiveFrom(), version.getEffectiveTo());
    }

    private void validateEveryCriterionHasBandsWithSignals(UUID versionId) {
        List<FrameworkCriterion> criteria = frameworkCriterionRepository.findByFrameworkVersionId(versionId);

        Set<String> presentCodes = criteria.stream().map(fc -> fc.getCode()).collect(Collectors.toSet());
        if (!presentCodes.equals(FrameworkCriterionCode.ALLOWED_CODES)) {
            throw new LocalizedIllegalArgumentException(FrameworkMessages.FRAMEWORK_VERSION_MUST_HAVE_EXACTLY_5, String.valueOf(FrameworkCriterionCode.ALLOWED_CODES));
        }

        List<UUID> criterionIds = criteria.stream().map(fc -> fc.getId()).collect(Collectors.toList());
        List<FrameworkCriterionBand> bands = frameworkCriterionBandRepository.findByFrameworkCriterionIdIn(criterionIds);

        Map<UUID, List<FrameworkCriterionBand>> bandsByCriterion = bands.stream().collect(Collectors.groupingBy(fcb -> fcb.getFrameworkCriterionId()));

        for (FrameworkCriterion criterion : criteria) {
            validateCriterionBandsHaveSignals(criterion, bandsByCriterion.getOrDefault(criterion.getId(), List.of()));
        }
    }

    private void validateCriterionBandsHaveSignals(FrameworkCriterion criterion, List<FrameworkCriterionBand> criterionBands) {
        if (criterionBands.isEmpty()) {
            throw new LocalizedIllegalArgumentException(FrameworkMessages.CRITERION_MUST_HAVE_LEAST_ONE_RESULT, String.valueOf(criterion.getName()));
        }
        for (FrameworkCriterionBand band : criterionBands) {
            if (band.getPositiveSignals() == null || band.getPositiveSignals().values().isEmpty()
                    || band.getNegativeSignals() == null || band.getNegativeSignals().values().isEmpty()) {
                throw new LocalizedIllegalArgumentException(FrameworkMessages.CRITERION_MUST_HAVE_LEAST_ONE_POSITIVE, String.valueOf(criterion.getName()));
            }
        }
    }

    private void validateNoConflictingPublished(UUID frameworkId, UUID versionId, Instant effectiveFrom, Instant effectiveTo) {
        List<FrameworkVersion> published = frameworkVersionRepository.findByFrameworkIdAndStatus(frameworkId, FrameworkVersionStatus.PUBLISHED);
        boolean hasConflict = published.stream()
            .filter(v -> !v.getId().equals(versionId))
            .anyMatch(v -> rangesOverlap(effectiveFrom, effectiveTo, v.getEffectiveFrom(), v.getEffectiveTo()));
        if (hasConflict) {
            throw new LocalizedIllegalArgumentException(FrameworkMessages.PUBLISHED_VERSION_EFFECTIVE_PERIOD_ALREADY_EXISTS);
        }
    }

    private boolean rangesOverlap(Instant from1, Instant to1, Instant from2, Instant to2) {
        Instant start1 = from1 != null ? from1 : Instant.MIN;
        Instant start2 = from2 != null ? from2 : Instant.MIN;
        Instant end1 = to1 != null ? to1 : Instant.MAX;
        Instant end2 = to2 != null ? to2 : Instant.MAX;
        return start1.isBefore(end2) && start2.isBefore(end1);
    }
}
