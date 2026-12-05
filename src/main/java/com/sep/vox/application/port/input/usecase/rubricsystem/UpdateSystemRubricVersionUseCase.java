package com.sep.vox.application.port.input.usecase.rubricsystem;

import com.sep.vox.domain.model.rubric.Rubric;
import com.sep.vox.domain.model.rubric.RubricVersion;
import com.sep.vox.domain.service.rubric.ScoreRangeValidator;
import com.sep.vox.application.common.StringNormalization;
import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.exception.UnauthorizedException;
import com.sep.vox.application.port.input.command.rubricsystem.UpdateSystemRubricVersionCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.model.rubric.RubricOwnerType;
import com.sep.vox.domain.model.rubric.RubricStatus;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.RubricCriterionRepository;
import com.sep.vox.domain.repository.RubricRepository;
import com.sep.vox.domain.repository.RubricResultBandRepository;
import com.sep.vox.domain.repository.RubricVersionRepository;
import com.sep.vox.domain.repository.UserRepository;
import com.sep.vox.application.exception.DataConflictException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import com.sep.vox.domain.message.RubricSystemMessages;
import com.sep.vox.domain.message.MessageKey;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;

@Service
@RequiredArgsConstructor
public class UpdateSystemRubricVersionUseCase
        implements IUseCase<UpdateSystemRubricVersionCommand, UUID> {

    private final RubricVersionRepository rubricVersionRepository;
    private final RubricRepository rubricRepository;
    private final UserRepository userRepository;
    private final UserContextPort userContextPort;
    private final RubricResultBandRepository rubricResultBandRepository;
    private final RubricCriterionRepository rubricCriterionRepository;

    @Override
    @Transactional
    public UUID execute(UpdateSystemRubricVersionCommand command) {
        requireActiveCurrentUser();
        RubricVersion version = loadDraftVersionOfSystemRubric(command.versionId());

        String safeName = normalizeRequiredText(
                command.name(),
                RubricSystemMessages.RUBRIC_VERSION_NAME_MUST_NOT_EMPTY
        );

        boolean descriptionBlank = isBlankDescription(command.description());
        boolean descriptionProvided = command.descriptionProvided() && !descriptionBlank;
        String safeDescription = (command.description() != null && !descriptionBlank)
                ? StringNormalization.trimAndCollapseSpaces(command.description())
                : null;

        requireValidEffectivePeriod(command, version);
        requireValidScoringScale(command, version);

        updateVersionAtomically(command, safeName, safeDescription, descriptionProvided);

        return command.versionId();
    }

    // Empty (null or blank) is treated as unchanged -- keep the old description (SQL COALESCE),
    // consistent with UpdateSystemRubricCriterionUseCase/UpdateSystemRubricResultBandUseCase. It used
    // to use normalizeRequiredText(), which required a description, contradicting the partial update
    // of the other fields of the version. A blank description keeps the stored one; an explicit null clears it.
    private boolean isBlankDescription(String description) {
        return description != null && description.isBlank();
    }

    private void requireActiveCurrentUser() {
        UUID currentUserId = userContextPort.getCurrentAuthenticatedUserId();

        if (!userRepository.existsByIdAndStatus(currentUserId, UserStatus.ACTIVE)) {
            throw new UnauthorizedException(RubricSystemMessages.ACCOUNT_DOES_NOT_EXIST_LOCKED);
        }
    }

    private RubricVersion loadDraftVersionOfSystemRubric(UUID versionId) {
        RubricVersion version = rubricVersionRepository.findById(versionId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(RubricSystemMessages.RUBRIC_VERSION_NOT_FOUND_3)
                );

        if (version.getStatus() != RubricStatus.DRAFT) {
            throw new LocalizedIllegalArgumentException(
                    RubricSystemMessages.INFORMATION_UPDATED_WHILE_VERSION_DRAFT_STATUS
            );
        }

        Rubric rubric = rubricRepository.findById(version.getRubricId())
                .orElseThrow(() ->
                        new ResourceNotFoundException(RubricSystemMessages.PARENT_RUBRIC_NOT_FOUND)
                );

        if (rubric.getOwnerType() != RubricOwnerType.SYSTEM) {
            throw new ForbiddenException(
                    RubricSystemMessages.ACTION_DENIED_RUBRIC_BELONGS_SCHOOL
            );
        }
        return version;
    }

    // Partial update: any field that is not passed (null) keeps the current value of the version
    // (updateRubricVersionAtomic uses COALESCE(:param, v.field) at the SQL layer), except effectiveTo,
    // which is cleared by an explicit null.
    private void requireValidEffectivePeriod(UpdateSystemRubricVersionCommand command, RubricVersion version) {
        Instant finalEffectiveFrom = command.effectiveFrom() != null
                ? command.effectiveFrom() : version.getEffectiveFrom();

        Instant finalEffectiveTo = command.effectiveToProvided()
                ? command.effectiveTo() : version.getEffectiveTo();

        if (finalEffectiveTo != null
                && finalEffectiveFrom.isAfter(finalEffectiveTo)) {
            throw new LocalizedIllegalArgumentException(
                    RubricSystemMessages.EFFECTIVE_START_DATE_MUST_NOT_LATER
            );
        }
    }

    private void requireValidScoringScale(UpdateSystemRubricVersionCommand command, RubricVersion version) {
        BigDecimal finalScoreMin = command.scoringScaleMin() != null
                ? command.scoringScaleMin() : version.getScoringScaleMin();

        BigDecimal finalScoreMax = command.scoringScaleMax() != null
                ? command.scoringScaleMax() : version.getScoringScaleMax();

        if (finalScoreMin.compareTo(finalScoreMax) > 0) {
            throw new LocalizedIllegalArgumentException(
                    RubricSystemMessages.MINIMUM_SCORE_MUST_NOT_GREATER_THAN
            );
        }

        // Block narrowing the scoring scale so that ResultBands/Criteria created earlier would fall outside the new scale
        rubricResultBandRepository.findByRubricVersionId(command.versionId()).forEach(band ->
                ScoreRangeValidator.assertWithinScale(finalScoreMin, finalScoreMax,
                        band.getScoreMin(), band.getScoreMax(), band.getName()));
        rubricCriterionRepository.findByRubricVersionId(command.versionId()).forEach(criterion ->
                ScoreRangeValidator.assertWithinScale(finalScoreMin, finalScoreMax,
                        criterion.getMinScore(), criterion.getMaxScore(), criterion.getName()));
    }

    // Passes null for the code to keep the old code. For the fields that support partial updates
    // (effectiveFrom/scoringScaleMin/scoringScaleMax), the original value (possibly null) goes straight from
    // the command so the SQL COALESCE keeps the value currently in the DB at the time of the update -- this
    // avoids overwriting with the `version` snapshot read earlier (a lost update when another request updates
    // these fields concurrently). The merged values are only used to validate business rules.
    private void updateVersionAtomically(UpdateSystemRubricVersionCommand command, String safeName,
                                         String safeDescription, boolean descriptionProvided) {
        String safeMethod = command.totalScoreMethod() == null ? null : command.totalScoreMethod().name();
        try {
            rubricVersionRepository.updateRubricVersionAtomic(
                    command.versionId(),
                    null,
                    safeName,
                    safeDescription,
                    descriptionProvided,
                    command.effectiveFrom(),
                    command.effectiveTo(),
                    command.effectiveToProvided(),
                    command.scoringScaleMin(),
                    command.scoringScaleMax(),
                    safeMethod
            );
        } catch (DataConflictException e) {
            throw new LocalizedIllegalArgumentException(
                    RubricSystemMessages.CANNOT_UPDATE_RUBRIC_VERSION_BECAUSE_DATA
            );
        }
    }

    private String normalizeRequiredText(String value, MessageKey errorMessage) {
        if (value == null) {
            throw new LocalizedIllegalArgumentException(errorMessage);
        }

        String normalizedValue = StringNormalization.trimAndCollapseSpaces(value);

        if (normalizedValue.isBlank()) {
            throw new LocalizedIllegalArgumentException(errorMessage);
        }

        return normalizedValue;
    }
}
