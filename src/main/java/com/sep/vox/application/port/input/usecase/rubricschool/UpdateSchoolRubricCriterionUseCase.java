package com.sep.vox.application.port.input.usecase.rubricschool;

import com.sep.vox.domain.model.rubric.Rubric;
import com.sep.vox.domain.model.rubric.RubricCriterion;
import com.sep.vox.domain.model.rubric.RubricVersion;
import com.sep.vox.domain.model.school.School;
import com.sep.vox.domain.model.school.SchoolUser;
import com.sep.vox.domain.service.rubric.RubricOrderValidator;
import com.sep.vox.domain.service.rubric.ScoreRangeValidator;
import com.sep.vox.application.common.StringNormalization;
import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.exception.UnauthorizedException;
import com.sep.vox.application.port.input.command.rubricschool.UpdateSchoolRubricCriterionCommand;
import com.sep.vox.application.port.input.service.RubricCriterionExamplesNormalizer;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.model.rubric.RubricOwnerType;
import com.sep.vox.domain.model.rubric.RubricStatus;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.*;
import com.sep.vox.application.exception.DataConflictException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import com.sep.vox.domain.message.RubricSchoolMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;

@Service
@RequiredArgsConstructor
public class UpdateSchoolRubricCriterionUseCase implements IUseCase<UpdateSchoolRubricCriterionCommand, UUID> {

    private final RubricCriterionRepository rubricCriterionRepository;
    private final RubricVersionRepository rubricVersionRepository;
    private final RubricRepository rubricRepository;
    private final UserRepository userRepository;
    private final UserContextPort userContextPort;
    private final SchoolRepository schoolRepository;
    private final SchoolUserRepository schoolUserRepository;
    private final RubricCriterionExamplesNormalizer examplesNormalizer;

    @Override
    @Transactional
    public UUID execute(UpdateSchoolRubricCriterionCommand command) {
        UUID currentUserId = userContextPort.getCurrentAuthenticatedUserId();
        requireActiveSchoolMember(currentUserId, command.schoolId());

        RubricCriterion criterion = rubricCriterionRepository.findById(command.criterionId())
                .orElseThrow(() -> new ResourceNotFoundException(RubricSchoolMessages.CRITERION_NOT_FOUND_2));
        RubricVersion version = loadDraftVersionOwnedBySchool(criterion, command.schoolId());

        // The code must not change after creation, so it is never updated.
        String safeName = (command.name() != null && !command.name().isBlank()) ? StringNormalization.trimAndCollapseSpaces(command.name()) : null;
        // A blank description keeps the stored one; an explicit null clears it.
        boolean descriptionBlank = command.description() != null && command.description().isBlank();
        boolean descriptionProvided = command.descriptionProvided() && !descriptionBlank;
        String safeDesc = (command.description() != null && !descriptionBlank) ? StringNormalization.trimAndCollapseSpaces(command.description()) : null;
        requireValidWeightAndOrder(command);
        requireValidScoresAndOrder(command, criterion, version, safeName);

        // Validate the examples JSON (guarded by the RubricCriterionExamples value object) and rewrite it in
        // the {"values": [...]} shape before saving to the database.
        String examplesJsonToPersist = examplesNormalizer.normalize(command.examplesJson());
        updateCriterionAtomically(command, safeName, safeDesc, descriptionProvided, examplesJsonToPersist);
        return command.criterionId();
    }

    private void requireActiveSchoolMember(UUID currentUserId, UUID schoolId) {
        if (!userRepository.existsByIdAndStatus(currentUserId, UserStatus.ACTIVE)) {
            throw new UnauthorizedException(RubricSchoolMessages.ACCOUNT_DOES_NOT_EXIST_OR_LOCKED);
        }

        SchoolUser schoolUser = schoolUserRepository.findByUserId(currentUserId)
                .orElseThrow(() -> new ForbiddenException(RubricSchoolMessages.ACCOUNT_NOT_LINKED_SCHOOL));
        if (!schoolUser.getSchoolId().equals(schoolId)) {
            throw new ForbiddenException(RubricSchoolMessages.SECURITY_YOU_NOT_ALLOWED_EDIT_DATA);
        }
        School school = schoolRepository.findById(schoolId)
                .orElseThrow(() -> new ResourceNotFoundException(RubricSchoolMessages.SCHOOL_NOT_FOUND));
        if (!school.isActive()) {
            throw new ForbiddenException(RubricSchoolMessages.SCHOOL_DISABLED);
        }
    }

    // The Criterion must belong to a Rubric of the caller's school.
    private RubricVersion loadDraftVersionOwnedBySchool(RubricCriterion criterion, UUID schoolId) {
        RubricVersion version = rubricVersionRepository.findById(criterion.getRubricVersionId())
                .orElseThrow(() -> new ResourceNotFoundException(RubricSchoolMessages.RUBRIC_VERSION_CONTAINING_CRITERION_NOT_FOUND));
        if (version.getStatus() != RubricStatus.DRAFT) {
            throw new LocalizedIllegalArgumentException(RubricSchoolMessages.CRITERIA_CAN_ONLY_EDITED_WHILE_RUBRIC);
        }

        Rubric rubric = rubricRepository.findById(version.getRubricId())
                .orElseThrow(() -> new ResourceNotFoundException(RubricSchoolMessages.PARENT_RUBRIC_NOT_FOUND));
        if (rubric.getOwnerType() != RubricOwnerType.SCHOOL || !rubric.getSchoolId().equals(schoolId)) {
            throw new ForbiddenException(RubricSchoolMessages.ACTION_DENIED_CRITERION_DOES_NOT_BELONG);
        }
        return version;
    }

    private void requireValidWeightAndOrder(UpdateSchoolRubricCriterionCommand command) {
        // Guard added 2026-08-14: see the reason in CreateSchoolRubricCriterionUseCase -- the REST path and the
        // file-import path read "20%" in two ways that differ by a factor of 100.
        if (command.weight() != null
                && (command.weight().compareTo(BigDecimal.ZERO) < 0
                        || command.weight().compareTo(BigDecimal.ONE) > 0)) {
            throw new LocalizedIllegalArgumentException(RubricSchoolMessages.WEIGHT_MUST_BETWEEN_0_AND_1);
        }
        if (command.order() != null && command.order() <= 0) {
            throw new LocalizedIllegalArgumentException(RubricSchoolMessages.ORDER_MUST_GREATER_THAN_0);
        }
    }

    private void requireValidScoresAndOrder(UpdateSchoolRubricCriterionCommand command, RubricCriterion criterion,
                                            RubricVersion version, String safeName) {
        BigDecimal finalMinScore = command.minScore() != null ? command.minScore() : criterion.getMinScore();
        BigDecimal finalMaxScore = command.maxScore() != null ? command.maxScore() : criterion.getMaxScore();
        if (finalMinScore.compareTo(finalMaxScore) > 0) {
            throw new LocalizedIllegalArgumentException(RubricSchoolMessages.MINIMUM_SCORE_MINSCORE_MUST_NOT_GREATER);
        }

        String nameForError = safeName != null ? safeName : criterion.getName();
        ScoreRangeValidator.assertWithinScale(version.getScoringScaleMin(), version.getScoringScaleMax(),
                finalMinScore, finalMaxScore, nameForError);

        if (command.order() != null) {
            Set<Integer> siblingOrders = rubricCriterionRepository.findByRubricVersionId(criterion.getRubricVersionId())
                    .stream()
                    .filter(c -> !c.getId().equals(criterion.getId()))
                    .map(c -> c.getOrder())
                    .collect(Collectors.toCollection(HashSet::new));
            RubricOrderValidator.assertNoDuplicateOrder(siblingOrders, command.order(), nameForError);
        }
    }

    private void updateCriterionAtomically(UpdateSchoolRubricCriterionCommand command, String safeName, String safeDesc,
                                           boolean descriptionProvided, String examplesJsonToPersist) {
        try {
            rubricCriterionRepository.updateCriterionAtomic(
                    command.criterionId(),
                    null,
                    safeName,
                    safeDesc,
                    descriptionProvided,
                    examplesJsonToPersist,
                    command.examplesJsonProvided(),
                    command.weight(),
                    command.minScore(),
                    command.maxScore(),
                    command.order(),
                    command.isRequired()
            );
        } catch (DataConflictException e) {
            throw new LocalizedIllegalArgumentException(RubricSchoolMessages.CANNOT_UPDATE_CRITERION_BECAUSE_DATA_DUPLICATED);
        }
    }
}